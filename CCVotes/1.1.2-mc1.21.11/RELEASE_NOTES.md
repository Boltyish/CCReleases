# CCVotes 1.1.2 (Paper 1.21.11, Java 21, NuVotifier 2.7.3)

- Votes for Bedrock players count, with or without the dot in front of the name.
- A seven-day streak gives four units of the chosen reward material (it was one) and one armor trim template.
- When a website's vote is refused, the console and `votes status` say why. This needs `debug: true` in plugins/Votifier/config.yml; tokens and voters' addresses stay hidden.

Install: replace the 1.1.1 jar and restart. votes.db is kept, no migration.
Roll back: put the 1.1.1 jar back and restart.

Tested: 31 automatic tests and a start on a copy of the live server. Not tested: a real vote from a website.
