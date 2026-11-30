-- Claim disputes are separate from claim decisions. These tables and RPCs
-- never modify claims or items.

CREATE TABLE public.claim_disputes (
    id UUID PRIMARY KEY DEFAULT pg_catalog.gen_random_uuid(),
    claim_id UUID NOT NULL
        REFERENCES public.claims(id) ON DELETE CASCADE,
    reporter_id UUID NOT NULL
        REFERENCES auth.users(id) ON DELETE CASCADE,
    explanation TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'OPEN', 'RESOLVED', 'DISMISSED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT pg_catalog.now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT pg_catalog.now(),
    resolved_at TIMESTAMPTZ,
    resolved_by UUID REFERENCES auth.users(id),
    resolution_note TEXT,
    CONSTRAINT claim_disputes_unique_reporter_claim
        UNIQUE (claim_id, reporter_id),
    CONSTRAINT claim_disputes_resolution_fields_consistent CHECK (
        (
            status IN ('RESOLVED', 'DISMISSED')
            AND resolved_at IS NOT NULL
            AND resolved_by IS NOT NULL
        ) OR (
            status NOT IN ('RESOLVED', 'DISMISSED')
            AND resolved_at IS NULL
            AND resolved_by IS NULL
        )
    ),
    CONSTRAINT claim_disputes_explanation_length
        CHECK (pg_catalog.char_length(pg_catalog.btrim(explanation)) BETWEEN 10 AND 5000),
    CONSTRAINT claim_disputes_resolution_note_length
        CHECK (resolution_note IS NULL OR pg_catalog.char_length(resolution_note) <= 2000)
);

CREATE INDEX claim_disputes_reporter_created_at_idx
    ON public.claim_disputes (reporter_id, created_at DESC);
CREATE INDEX claim_disputes_status_created_at_idx
    ON public.claim_disputes (status, created_at DESC);
CREATE INDEX claim_disputes_claim_id_idx
    ON public.claim_disputes (claim_id);

CREATE TABLE public.claim_dispute_evidence (
    id UUID PRIMARY KEY DEFAULT pg_catalog.gen_random_uuid(),
    dispute_id UUID NOT NULL
        REFERENCES public.claim_disputes(id) ON DELETE CASCADE,
    object_path TEXT NOT NULL UNIQUE,
    mime_type TEXT NOT NULL
        CHECK (mime_type IN ('image/jpeg', 'image/png', 'image/webp')),
    file_size_bytes BIGINT NOT NULL
        CHECK (file_size_bytes BETWEEN 1 AND 5242880),
    created_at TIMESTAMPTZ NOT NULL DEFAULT pg_catalog.now()
);

CREATE INDEX claim_dispute_evidence_dispute_id_idx
    ON public.claim_dispute_evidence (dispute_id);

ALTER TABLE public.claim_disputes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.claim_dispute_evidence ENABLE ROW LEVEL SECURITY;

CREATE POLICY claim_disputes_select_reporter_or_staff
    ON public.claim_disputes
    FOR SELECT
    TO authenticated
    USING (
        reporter_id = (SELECT auth.uid())
        OR (
            (SELECT public.is_staff())
            AND status IN ('OPEN', 'RESOLVED', 'DISMISSED')
        )
    );

CREATE POLICY claim_dispute_evidence_select_reporter_or_staff
    ON public.claim_dispute_evidence
    FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.claim_disputes AS dispute
            WHERE dispute.id = claim_dispute_evidence.dispute_id
              AND (
                  dispute.reporter_id = (SELECT auth.uid())
                  OR (
                      (SELECT public.is_staff())
                      AND dispute.status IN ('OPEN', 'RESOLVED', 'DISMISSED')
                  )
              )
        )
    );

-- Reads are limited by RLS. All client writes go through the RPCs below.
REVOKE ALL PRIVILEGES ON TABLE public.claim_disputes
    FROM PUBLIC, anon, authenticated;
REVOKE ALL PRIVILEGES ON TABLE public.claim_dispute_evidence
    FROM PUBLIC, anon, authenticated;
GRANT SELECT ON TABLE public.claim_disputes, public.claim_dispute_evidence
    TO authenticated;

-- Create or resume the authenticated student's draft. A claim must still be
-- pending, and a claimant cannot dispute their own claim.
CREATE OR REPLACE FUNCTION public.create_claim_dispute_draft(
    p_claim_id UUID,
    p_explanation TEXT
)
RETURNS public.claim_disputes
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id UUID;
    v_claimant_id UUID;
    v_claim_status TEXT;
    v_dispute public.claim_disputes;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication is required to submit a dispute.';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM public.profiles AS profile
        WHERE profile.id = v_user_id
          AND profile.role = 'STUDENT'
    ) THEN
        RAISE EXCEPTION 'Only authenticated students may submit disputes.';
    END IF;

    IF p_explanation IS NULL
       OR pg_catalog.char_length(pg_catalog.btrim(p_explanation)) NOT BETWEEN 10 AND 5000 THEN
        RAISE EXCEPTION 'Explanation must be between 10 and 5000 characters.';
    END IF;

    SELECT claim.claimant_id, claim.status::TEXT
    INTO v_claimant_id, v_claim_status
    FROM public.claims AS claim
    WHERE claim.id = p_claim_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Claim % does not exist.', p_claim_id;
    END IF;
    IF v_claim_status IS DISTINCT FROM 'PENDING_REVIEW' THEN
        RAISE EXCEPTION 'Only pending claims can be disputed.';
    END IF;
    IF v_claimant_id = v_user_id THEN
        RAISE EXCEPTION 'You cannot dispute your own claim.';
    END IF;

    INSERT INTO public.claim_disputes (claim_id, reporter_id, explanation)
    VALUES (p_claim_id, v_user_id, pg_catalog.btrim(p_explanation))
    ON CONFLICT (claim_id, reporter_id) DO NOTHING
    RETURNING * INTO v_dispute;

    IF NOT FOUND THEN
        SELECT dispute.*
        INTO v_dispute
        FROM public.claim_disputes AS dispute
        WHERE dispute.claim_id = p_claim_id
          AND dispute.reporter_id = v_user_id
        FOR UPDATE;

        IF v_dispute.status <> 'DRAFT' THEN
            RAISE EXCEPTION 'A dispute has already been submitted for this claim.';
        END IF;

        UPDATE public.claim_disputes AS dispute
        SET explanation = pg_catalog.btrim(p_explanation),
            updated_at = pg_catalog.now()
        WHERE dispute.id = v_dispute.id
        RETURNING dispute.* INTO v_dispute;
    END IF;

    RETURN v_dispute;
END;
$$;

-- Release only an unused reservation from the caller's own draft. Uploaded
-- objects must be removed through the Storage API, never by deleting rows in
-- storage.objects; this function refuses to release a path that already exists.
CREATE OR REPLACE FUNCTION public.release_claim_dispute_evidence_reservation(
    p_evidence_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id UUID;
    v_dispute public.claim_disputes;
    v_object_path TEXT;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication is required to release evidence.';
    END IF;

    SELECT dispute.*
    INTO v_dispute
    FROM public.claim_disputes AS dispute
    JOIN public.claim_dispute_evidence AS evidence
      ON evidence.dispute_id = dispute.id
    WHERE evidence.id = p_evidence_id
    FOR UPDATE OF dispute;

    IF NOT FOUND OR v_dispute.reporter_id <> v_user_id THEN
        RAISE EXCEPTION 'Evidence reservation was not found for this user.';
    END IF;
    IF v_dispute.status <> 'DRAFT' THEN
        RAISE EXCEPTION 'Evidence reservations cannot be changed after submission.';
    END IF;

    SELECT evidence.object_path
    INTO v_object_path
    FROM public.claim_dispute_evidence AS evidence
    WHERE evidence.id = p_evidence_id
      AND evidence.dispute_id = v_dispute.id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Evidence reservation no longer exists.';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM storage.objects AS object
        WHERE object.bucket_id = 'claim-dispute-evidence'
          AND object.name = v_object_path
    ) THEN
        RAISE EXCEPTION 'Uploaded evidence cannot be released as an unused reservation.';
    END IF;

    DELETE FROM public.claim_dispute_evidence AS evidence
    WHERE evidence.id = p_evidence_id
      AND evidence.dispute_id = v_dispute.id;

    UPDATE public.claim_disputes AS dispute
    SET updated_at = pg_catalog.now()
    WHERE dispute.id = v_dispute.id;

    RETURN TRUE;
END;
$$;

-- Storage's INSERT policy calls this function. Its row locks remain held for
-- the database transaction that validates and records the Storage object,
-- preventing cleanup from racing that metadata insert.
CREATE OR REPLACE FUNCTION public.lock_claim_dispute_evidence_upload(
    p_object_path TEXT,
    p_mime_type TEXT,
    p_file_size TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id UUID;
    v_dispute_id UUID;
    v_reporter_id UUID;
    v_dispute_status TEXT;
    v_reserved_mime_type TEXT;
    v_reserved_file_size BIGINT;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RETURN FALSE;
    END IF;

    SELECT evidence.dispute_id
    INTO v_dispute_id
    FROM public.claim_dispute_evidence AS evidence
    WHERE evidence.object_path = p_object_path;
    IF NOT FOUND THEN
        RETURN FALSE;
    END IF;

    -- Keep the same dispute-then-evidence lock order as reservation cleanup.
    SELECT dispute.reporter_id, dispute.status
    INTO v_reporter_id, v_dispute_status
    FROM public.claim_disputes AS dispute
    WHERE dispute.id = v_dispute_id
    FOR SHARE;
    IF NOT FOUND
       OR v_reporter_id <> v_user_id
       OR v_dispute_status <> 'DRAFT'
       OR NOT EXISTS (
           SELECT 1
           FROM public.profiles AS profile
           WHERE profile.id = v_user_id
             AND profile.role = 'STUDENT'
       ) THEN
        RETURN FALSE;
    END IF;

    SELECT evidence.mime_type, evidence.file_size_bytes
    INTO v_reserved_mime_type, v_reserved_file_size
    FROM public.claim_dispute_evidence AS evidence
    WHERE evidence.object_path = p_object_path
      AND evidence.dispute_id = v_dispute_id
    FOR SHARE;
    IF NOT FOUND THEN
        RETURN FALSE;
    END IF;

    -- Storage's system metadata records the request MIME type and byte size.
    -- These comparisons do not inspect or validate the image's actual bytes.
    RETURN p_mime_type = v_reserved_mime_type
       AND p_file_size = v_reserved_file_size::TEXT;
END;
$$;

-- Reserve a unique object path before upload. The row lock serializes calls
-- for this draft, so a fourth reservation cannot pass the three-file limit.
CREATE OR REPLACE FUNCTION public.reserve_claim_dispute_evidence(
    p_dispute_id UUID,
    p_mime_type TEXT,
    p_file_size_bytes BIGINT
)
RETURNS TEXT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id UUID;
    v_dispute public.claim_disputes;
    v_count BIGINT;
    v_extension TEXT;
    v_object_path TEXT;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication is required to reserve evidence.';
    END IF;

    SELECT dispute.*
    INTO v_dispute
    FROM public.claim_disputes AS dispute
    WHERE dispute.id = p_dispute_id
    FOR UPDATE;

    IF NOT FOUND OR v_dispute.reporter_id <> v_user_id THEN
        RAISE EXCEPTION 'Dispute draft was not found for this user.';
    END IF;
    IF v_dispute.status <> 'DRAFT' THEN
        RAISE EXCEPTION 'Evidence can only be reserved for a draft dispute.';
    END IF;
    IF p_mime_type IS NULL
       OR p_mime_type NOT IN ('image/jpeg', 'image/png', 'image/webp') THEN
        RAISE EXCEPTION 'Evidence must be JPEG, PNG, or WebP.';
    END IF;
    IF p_file_size_bytes IS NULL OR p_file_size_bytes NOT BETWEEN 1 AND 5242880 THEN
        RAISE EXCEPTION 'Each evidence image must be no larger than 5 MB.';
    END IF;

    SELECT pg_catalog.count(*)
    INTO v_count
    FROM public.claim_dispute_evidence AS evidence
    WHERE evidence.dispute_id = p_dispute_id;
    IF v_count >= 3 THEN
        RAISE EXCEPTION 'A dispute may include no more than three images.';
    END IF;

    v_extension := CASE p_mime_type
        WHEN 'image/jpeg' THEN 'jpg'
        WHEN 'image/png' THEN 'png'
        ELSE 'webp'
    END;
    v_object_path := v_user_id::TEXT || '/' || p_dispute_id::TEXT || '/'
        || pg_catalog.gen_random_uuid()::TEXT || '.' || v_extension;

    INSERT INTO public.claim_dispute_evidence (
        dispute_id, object_path, mime_type, file_size_bytes
    )
    VALUES (
        p_dispute_id, v_object_path, p_mime_type, p_file_size_bytes
    );

    UPDATE public.claim_disputes AS dispute
    SET updated_at = pg_catalog.now()
    WHERE dispute.id = p_dispute_id;

    RETURN v_object_path;
END;
$$;

-- Finalization is possible only when all reserved objects exist and the
-- target claim remains pending. It does not alter the claim or its item.
CREATE OR REPLACE FUNCTION public.finalize_claim_dispute(
    p_dispute_id UUID
)
RETURNS public.claim_disputes
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id UUID;
    v_locked_claim_id UUID;
    v_dispute public.claim_disputes;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication is required to finalize a dispute.';
    END IF;

    -- Lock claim before dispute, matching draft creation's lock order and
    -- serializing finalization against staff claim review.
    SELECT dispute.*
    INTO v_dispute
    FROM public.claim_disputes AS dispute
    WHERE dispute.id = p_dispute_id;

    IF NOT FOUND OR v_dispute.reporter_id <> v_user_id THEN
        RAISE EXCEPTION 'Dispute draft was not found for this user.';
    END IF;

    SELECT claim.id
    INTO v_locked_claim_id
    FROM public.claims AS claim
    WHERE claim.id = v_dispute.claim_id
      AND claim.status = 'PENDING_REVIEW'
      AND claim.claimant_id IS DISTINCT FROM v_user_id
    FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Only another user''s pending claim can be disputed.';
    END IF;

    SELECT dispute.*
    INTO v_dispute
    FROM public.claim_disputes AS dispute
    WHERE dispute.id = p_dispute_id
    FOR UPDATE;

    IF NOT FOUND OR v_dispute.reporter_id <> v_user_id THEN
        RAISE EXCEPTION 'Dispute draft was not found for this user.';
    END IF;
    IF v_dispute.status <> 'DRAFT' THEN
        RAISE EXCEPTION 'Only a draft dispute can be finalized.';
    END IF;
    IF NOT EXISTS (
        SELECT 1
        FROM public.profiles AS profile
        WHERE profile.id = v_user_id
          AND profile.role = 'STUDENT'
    ) THEN
        RAISE EXCEPTION 'Only authenticated students may submit disputes.';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM public.claim_dispute_evidence AS evidence
        LEFT JOIN storage.objects AS object
          ON object.bucket_id = 'claim-dispute-evidence'
         AND object.name = evidence.object_path
        WHERE evidence.dispute_id = p_dispute_id
          AND (
              object.id IS NULL
              OR object.metadata ->> 'mimetype' IS DISTINCT FROM evidence.mime_type
              OR object.metadata ->> 'size' IS DISTINCT FROM evidence.file_size_bytes::TEXT
          )
    ) THEN
        RAISE EXCEPTION 'Every reserved evidence image must be uploaded before finalizing.';
    END IF;

    UPDATE public.claim_disputes AS dispute
    SET status = 'OPEN',
        updated_at = pg_catalog.now()
    WHERE dispute.id = p_dispute_id
      AND dispute.status = 'DRAFT'
    RETURNING dispute.* INTO v_dispute;

    RETURN v_dispute;
END;
$$;

CREATE OR REPLACE FUNCTION public.get_my_claim_disputes()
RETURNS SETOF public.claim_disputes
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id UUID;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication is required to read disputes.';
    END IF;
    IF NOT EXISTS (
        SELECT 1
        FROM public.profiles AS profile
        WHERE profile.id = v_user_id
          AND profile.role = 'STUDENT'
    ) THEN
        RAISE EXCEPTION 'This operation is available to students only.';
    END IF;

    RETURN QUERY
    SELECT dispute.*
    FROM public.claim_disputes AS dispute
    WHERE dispute.reporter_id = v_user_id
    ORDER BY dispute.created_at DESC;
END;
$$;

CREATE OR REPLACE FUNCTION public.get_staff_claim_disputes()
RETURNS SETOF public.claim_disputes
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'Authentication is required to read disputes.';
    END IF;
    IF NOT public.is_staff() THEN
        RAISE EXCEPTION 'Only staff members may read all disputes.';
    END IF;

    RETURN QUERY
    SELECT dispute.*
    FROM public.claim_disputes AS dispute
    WHERE dispute.status IN ('OPEN', 'RESOLVED', 'DISMISSED')
    ORDER BY dispute.created_at DESC;
END;
$$;

-- Staff may resolve or dismiss an open dispute. This function only updates
-- claim_disputes; it never changes the original claim or item.
CREATE OR REPLACE FUNCTION public.resolve_claim_dispute(
    p_dispute_id UUID,
    p_decision TEXT,
    p_resolution_note TEXT DEFAULT NULL
)
RETURNS public.claim_disputes
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_dispute public.claim_disputes;
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'Authentication is required to resolve disputes.';
    END IF;
    IF NOT public.is_staff() THEN
        RAISE EXCEPTION 'Only staff members may resolve disputes.';
    END IF;
    IF p_decision IS NULL OR p_decision NOT IN ('RESOLVED', 'DISMISSED') THEN
        RAISE EXCEPTION 'Decision must be RESOLVED or DISMISSED.';
    END IF;
    IF p_resolution_note IS NOT NULL
       AND pg_catalog.char_length(p_resolution_note) > 2000 THEN
        RAISE EXCEPTION 'Resolution note must not exceed 2000 characters.';
    END IF;

    UPDATE public.claim_disputes AS dispute
    SET status = p_decision,
        resolution_note = NULLIF(pg_catalog.btrim(p_resolution_note), ''),
        resolved_at = pg_catalog.now(),
        resolved_by = auth.uid(),
        updated_at = pg_catalog.now()
    WHERE dispute.id = p_dispute_id
      AND dispute.status = 'OPEN'
    RETURNING dispute.* INTO v_dispute;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Open dispute % does not exist.', p_dispute_id;
    END IF;

    RETURN v_dispute;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.create_claim_dispute_draft(UUID, TEXT)
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_claim_dispute_draft(UUID, TEXT)
    TO authenticated;

REVOKE EXECUTE ON FUNCTION public.reserve_claim_dispute_evidence(UUID, TEXT, BIGINT)
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.reserve_claim_dispute_evidence(UUID, TEXT, BIGINT)
    TO authenticated;

REVOKE EXECUTE ON FUNCTION public.release_claim_dispute_evidence_reservation(UUID)
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.release_claim_dispute_evidence_reservation(UUID)
    TO authenticated;

REVOKE EXECUTE ON FUNCTION public.lock_claim_dispute_evidence_upload(TEXT, TEXT, TEXT)
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.lock_claim_dispute_evidence_upload(TEXT, TEXT, TEXT)
    TO authenticated;

REVOKE EXECUTE ON FUNCTION public.finalize_claim_dispute(UUID)
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.finalize_claim_dispute(UUID)
    TO authenticated;

REVOKE EXECUTE ON FUNCTION public.get_my_claim_disputes()
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_my_claim_disputes()
    TO authenticated;

REVOKE EXECUTE ON FUNCTION public.get_staff_claim_disputes()
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_staff_claim_disputes()
    TO authenticated;

REVOKE EXECUTE ON FUNCTION public.resolve_claim_dispute(UUID, TEXT, TEXT)
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.resolve_claim_dispute(UUID, TEXT, TEXT)
    TO authenticated;

-- Private evidence bucket: the Storage service also enforces the file-size
-- and MIME allowlist configured here.
INSERT INTO storage.buckets (
    id, name, public, file_size_limit, allowed_mime_types
)
VALUES (
    'claim-dispute-evidence',
    'claim-dispute-evidence',
    FALSE,
    5242880,
    ARRAY['image/jpeg', 'image/png', 'image/webp']::TEXT[]
)
ON CONFLICT (id) DO UPDATE
SET name = EXCLUDED.name,
    public = FALSE,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

CREATE POLICY claim_dispute_evidence_upload_reserved_path
    ON storage.objects
    FOR INSERT
    TO authenticated
    WITH CHECK (
        bucket_id = 'claim-dispute-evidence'
        AND public.lock_claim_dispute_evidence_upload(
            storage.objects.name,
            storage.objects.metadata ->> 'mimetype',
            storage.objects.metadata ->> 'size'
        )
    );

CREATE POLICY claim_dispute_evidence_read_reporter_or_staff
    ON storage.objects
    FOR SELECT
    TO authenticated
    USING (
        bucket_id = 'claim-dispute-evidence'
        AND EXISTS (
            SELECT 1
            FROM public.claim_dispute_evidence AS evidence
            JOIN public.claim_disputes AS dispute
              ON dispute.id = evidence.dispute_id
            WHERE evidence.object_path = storage.objects.name
              AND (
                  dispute.reporter_id = (SELECT auth.uid())
                  OR (
                      (SELECT public.is_staff())
                      AND dispute.status IN ('OPEN', 'RESOLVED', 'DISMISSED')
                  )
              )
        )
    );
