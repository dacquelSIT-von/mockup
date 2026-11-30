-- Return only the requested claimant names to authenticated staff.
CREATE OR REPLACE FUNCTION public.get_staff_claimant_names(
    p_claimant_ids UUID[]
)
RETURNS TABLE (
    claimant_id UUID,
    full_name TEXT
)
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'Authentication is required to read claimant names.';
    END IF;
    IF NOT public.is_staff() THEN
        RAISE EXCEPTION 'Only staff members may read claimant names.';
    END IF;

    RETURN QUERY
    SELECT profile.id, profile.full_name::TEXT
    FROM public.profiles AS profile
    WHERE profile.id = ANY(COALESCE(p_claimant_ids, ARRAY[]::UUID[]));
END;
$$;

REVOKE ALL PRIVILEGES
    ON FUNCTION public.get_staff_claimant_names(UUID[])
    FROM PUBLIC, anon, authenticated;
GRANT EXECUTE
    ON FUNCTION public.get_staff_claimant_names(UUID[])
    TO authenticated;
