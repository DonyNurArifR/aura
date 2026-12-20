# T13: Adversarial security review (report only)
Review the live build as an attacker who controls: text in notes, shared files, contacts, calendar events, and the model's
output. Read SECURITY.md first, then core/src/main and app/src/main + app/src/live, both manifests.
Look for: ways a tool runs without the required approval or despite DENIED; approval showing something other than what runs;
grounding bypass for phone numbers/ids; cross-source leaks (e.g. knowledge.search reading what a DENIED policy hides);
exported components; intent injection; path or LIKE injection; user content in logs or notifications; data leaving the
device; download integrity; races (approval vs cancel/reset/policy change).
Write docs/SECURITY_REVIEW.md: findings ranked by severity, each with file:line, concrete attack, suggested fix. Only report
what you can trace in the code; say what you did not check. Change no other file.
