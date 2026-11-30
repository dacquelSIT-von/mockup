-- Recreate only the reserved evidence upload policy, accepting either Storage
-- metadata size field while retaining the same server-side reservation check.
DROP POLICY IF EXISTS claim_dispute_evidence_upload_reserved_path
    ON storage.objects;

CREATE POLICY claim_dispute_evidence_upload_reserved_path
    ON storage.objects
    FOR INSERT
    TO authenticated
    WITH CHECK (
        bucket_id = 'claim-dispute-evidence'
        AND public.lock_claim_dispute_evidence_upload(
            storage.objects.name,
            storage.objects.metadata ->> 'mimetype',
            COALESCE(
                storage.objects.metadata ->> 'size',
                storage.objects.metadata ->> 'contentLength'
            )
        )
    );
