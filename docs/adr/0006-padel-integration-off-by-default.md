# 6. The padel integration is off by default

- Status: accepted
- Date: 2026-12-08 (records the decision behind 0.12)

## Context

The app includes a remote for a padel scorer (Marcador Padel, a separate app by the same maintainer), but it is a general companion for Kronaby watches. Most users have no padel scorer, and the padel profile, actions and settings, with their Portuguese command names, would only confuse them. Existing users still score matches with it.

## Decision

- A switch in **Settings → Maintenance → Padel scorer**, off by default, shows or hides everything padel-related: the Padel profile, the padel actions, the Padel settings page and the `.PADEL` automation broadcast.
- Turning it on creates a Padel profile for command 1 if there is none. Turning it off sets the Padel profiles aside without deleting them.
- The scorer's commands and replies stay in Portuguese, as the scorer defines them; the app only translates its own words.

## Consequences

- New users see a general-purpose app; padel players turn the integration on once.
- Code paths that list profiles, actions or automation broadcasts must respect the switch (`PadelFeature`).
- The padel section of the documentation lives in the [user guide](../user-guide.md#padel-scorer-optional), not on the README's front page.
