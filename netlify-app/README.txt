SGR-AUTH Phone Approval v0.1

Goal:
PC waits for a phone decision. Phone approves or denies. If approved, PC returns to Auth0 /continue and GitHub login resumes.

Prototype flow:
1. Auth0 redirects browser to this site's index.html with ?state=...
2. index.html creates a challenge and shows its ID.
3. On the phone, open /phone.html and enter the challenge ID.
4. Tap APPROVE.
5. PC polls challenge status and automatically returns to Auth0 /continue.

This is intentionally a prototype:
- No biometrics
- No push notification
- No device registration
- No user binding
- Challenge IDs are manually entered

Next phases add those controls after basic phone approval works.
