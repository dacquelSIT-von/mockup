-- Create or resume a student's dispute draft by item. The function returns
-- only the dispute ID and does not expose the underlying claim ID.
CREATE OR REPLACE FUNCTION public.create_claim_dispute_draft_for_item(
    p_item_id UUID,
    p_explanation TEXT
)
RETURNS UUID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id UUID;
    v_item_status TEXT;
    v_eligible_claim_count BIGINT;
    v_claim_id UUID;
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

    -- Match review_claim's item-then-claim lock order so claim review cannot
    -- change this item's pending claims while this draft is being created.
    SELECT item.status::TEXT
    INTO v_item_status
    FROM public.items AS item
    WHERE item.id = p_item_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Item % does not exist.', p_item_id;
    END IF;
    IF v_item_status IS DISTINCT FROM 'CLAIM_PENDING' THEN
        RAISE EXCEPTION 'Item % does not have a claim pending review.', p_item_id;
    END IF;

    SELECT pg_catalog.count(*)
    INTO v_eligible_claim_count
    FROM public.claims AS claim
    WHERE claim.item_id = p_item_id
      AND claim.status::TEXT = 'PENDING_REVIEW'
      AND claim.claimant_id IS DISTINCT FROM v_user_id;

    IF v_eligible_claim_count = 0 THEN
        RAISE EXCEPTION 'No eligible pending claim was found for this item.';
    ELSIF v_eligible_claim_count > 1 THEN
        RAISE EXCEPTION 'Multiple eligible pending claims were found; a dispute draft cannot be created for this item.';
    END IF;

    SELECT claim.id
    INTO v_claim_id
    FROM public.claims AS claim
    WHERE claim.item_id = p_item_id
      AND claim.status::TEXT = 'PENDING_REVIEW'
      AND claim.claimant_id IS DISTINCT FROM v_user_id
    FOR UPDATE;

    INSERT INTO public.claim_disputes (claim_id, reporter_id, explanation)
    VALUES (v_claim_id, v_user_id, pg_catalog.btrim(p_explanation))
    ON CONFLICT (claim_id, reporter_id) DO NOTHING
    RETURNING * INTO v_dispute;

    IF NOT FOUND THEN
        SELECT dispute.*
        INTO v_dispute
        FROM public.claim_disputes AS dispute
        WHERE dispute.claim_id = v_claim_id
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

    RETURN v_dispute.id;
END;
$$;

REVOKE EXECUTE ON FUNCTION public.create_claim_dispute_draft_for_item(UUID, TEXT)
    FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.create_claim_dispute_draft_for_item(UUID, TEXT)
    TO authenticated;
