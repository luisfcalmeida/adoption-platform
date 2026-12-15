-- M3.5 indexes sessions by account id ("association:<id>") instead of the email, and each session now
-- records a handle, the client IP and the browser at login. Sessions from before have none of that, so
-- they are ended: everyone logs in once more after this deploy. The attributes go with them (ON DELETE CASCADE).
DELETE FROM SPRING_SESSION;
