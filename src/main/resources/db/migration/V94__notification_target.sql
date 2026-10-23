-- Where tapping a notification leads, as a client-neutral target: {"route": "SUBMISSION", "courseId": 10, ...}.
-- Each client maps the route to its own screen (web page, mobile screen), like Today Plan's `navigation`.
-- notifications.ref_url (a web path, never filled) stays for old rows and is no longer used.
ALTER TABLE notification_outbox ADD COLUMN target JSONB;
ALTER TABLE notifications ADD COLUMN target JSONB;
