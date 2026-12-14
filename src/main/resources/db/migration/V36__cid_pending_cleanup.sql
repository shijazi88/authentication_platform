-- =============================================================================
-- V36 — Yemen ID: remove citizens whose enrollment was never finished
--
-- An enrollment start creates the citizen row (PENDING) before any check, so a
-- mistyped or abandoned number stayed in the citizens list for ever. A job now
-- deletes PENDING citizens that never enrolled and have had no enrollment
-- activity for 24 h (PendingCitizenCleanup).
--
-- Their enrollment rows stay, for support and for the MOI cost trace:
--   * citizen_id becomes NULL when the citizen is deleted (was NOT NULL, no action);
--   * masked_number keeps the last four digits (XXXX-XXXX-1234) the admin list
--     showed, written by the job just before the delete;
--   * document_id becomes NULL when the ID card row goes (cid_documents is deleted
--     with its citizen by fk_cid_document_citizen ... on delete cascade).
-- =============================================================================

alter table cid_enrollments drop foreign key fk_cid_enrollment_citizen;
alter table cid_enrollments drop foreign key fk_cid_enrollment_document;

alter table cid_enrollments modify column citizen_id varchar(36) null;
alter table cid_enrollments add column masked_number varchar(20) null after citizen_id;

alter table cid_enrollments
    add constraint fk_cid_enrollment_citizen foreign key (citizen_id)
        references cid_citizens (id) on delete set null;
alter table cid_enrollments
    add constraint fk_cid_enrollment_document foreign key (document_id)
        references cid_documents (id) on delete set null;
