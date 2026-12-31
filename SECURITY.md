# Security

## Report a problem

Please do not open a public issue. Use **Security → Report a vulnerability** on the GitHub page of this repository. Say what you did, what happened and what an attacker could gain. This is a student project without a team on call, so an answer can take a few days.

Only the newest version is looked after.

## What CivicFix is made for

It is made to run on one computer, for trying and learning. `docker compose up` opens it to that computer only. Before anyone puts it on the internet it needs at least HTTPS, watched backups, a way to reset a password, and a person who answers for the data.

## What it already does

- Passwords are stored with BCrypt. Wrong ones are limited per account and address, counted in the database.
- Access tokens last 15 minutes. The refresh token is in a cookie that scripts cannot read, changes with every use and ends all sessions if an old one is used again. An old one still works for 30 seconds, in case the answer with the new one was lost.
- Every address of the API needs a sign-in unless `SecurityConfig` lists it as public. Services check role, department and owner.
- Photos are checked, drawn again without their hidden data (such as GPS), and stay private until an admin approves them.
- The web server sends a content security policy without inline scripts.
- Passwords for the database and tokens are made on the first start. None is in Git.

## Known limits

- Registration does not check that an email address is real, and there is no password reset.
- Anyone who can control Docker on the computer can read the data.
- Searching for an area on the map sends the words to OpenStreetMap's Nominatim, and map pictures come from OpenStreetMap.
