-- The answer given in the Diagnostic, which is what the Mastery State is derived from: summary is only text for people.
-- Every DIAGNOSTIC evidence has one, and no other type does.
alter table evidence
    add column diagnostic_answer text,
    add constraint evidence_diagnostic_answer_check
        check (diagnostic_answer in ('NEVER_SEEN', 'SEEN_NOT_MASTERED', 'PARTIALLY_MASTERED', 'WELL_MASTERED')),
    add constraint evidence_diagnostic_answer_type_check
        check ((type = 'DIAGNOSTIC') = (diagnostic_answer is not null));
