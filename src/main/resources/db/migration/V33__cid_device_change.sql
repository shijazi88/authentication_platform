-- =============================================================================
-- V33 — Yemen ID device change (moving to a new phone)
--
-- Spec: docs/YEMEN_ID_DEVELOPER_SPEC.md §3.9, §4.5.
--
-- A citizen who already has an ACTIVE Yemen ID moves to a new phone by going
-- through the same steps as enrollment (ID card + one fingerprint matched at
-- MOI + a new device key). The enrollment row records which of the two it is.
-- On completion the old device becomes REPLACED, pending confirmation requests
-- are cancelled (cid_challenges.status = CANCELLED, a new value for the
-- existing varchar column) and every authenticator gets a new secret.
-- =============================================================================

alter table cid_enrollments
    add column kind varchar(20) not null default 'ENROLLMENT' after citizen_id;   -- ENROLLMENT | DEVICE_CHANGE
