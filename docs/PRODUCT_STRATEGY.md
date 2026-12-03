# MzFit competitive direction — December 3, 2026

## Decision

Win a specific job first: help an adult get a strength session planned, logged and understood at home or in the gym, with no MzFit account required. Everyone is a long-term aspiration, not a validated audience claim. Do not position the app as medical care, rehabilitation, an independently validated AI trainer, or the best product for every sport and disability.

There is no verified single worldwide #1 fitness app in this analysis. Play rankings depend on category, market and date. These benchmarks use official product descriptions, not hands-on competitor performance tests or customer interviews.

| User job | Published benchmark | MzFit 0.9.0 response | Remaining gap |
| --- | --- | --- | --- |
| Know what to train | Fitbod describes goals, experience, equipment and duration as workout inputs | Three-step starter builder with 72 equipment/experience/goal/time combinations; editable preview before saving | Rule-based templates, not adaptive multi-week programming or recovery modeling |
| Log with little friction | Hevy emphasizes routines and set tracking | Previous-session reuse, copy last logged set, protected live swaps and existing durable drafts | Supersets, RPE/RIR, plate calculator, Wear OS and haptics remain future work |
| Understand progress | Hevy emphasizes progress tracking | Session review, comparison with prior matching movement selection, recorded load bests and existing graphs | No validated strength score, inferred calories or clinical readiness score |
| Learn movements | Nike Training Club emphasizes trainer-led content | 33 original text guides and eight animations, including no-equipment and dumbbell movements | No comparable professional video/coaching catalog or accessible seated program |
| Keep and share a plan | Routine reuse lowers repeated setup effort | Portable routine JSON, fresh identity on import, review before save, bounded file reads | Full-history restore, cloud backup and cross-device synchronization are not implemented |

Sources: [Fitbod generation](https://help.fitbod.me/hc/en-us/articles/360004429814-How-Fitbod-Creates-Your-Workout), [Hevy features](https://www.hevyapp.com/features/), [Nike Play listing](https://play.google.com/store/apps/details?id=com.nike.ntc).

## Positioning and honest claims

Core message: **Your next strength session, made clear.**

Support: choose your equipment and time, customize a starting routine, log every set, and see what changed. Train without a MzFit account; your training history is stored on your device. Optional camera features use Google ML Kit and its disclosed diagnostic services. Never advertise zero data collection or universal safe-form detection.

Primary launch audiences: adults returning to basic strength training and people alternating home dumbbells and gym sessions. Experienced lifters can customize routines, but advanced programming is not yet the differentiator. Youth, rehabilitation, pregnancy-specific and disability-specific programming need qualified research/content review before targeting those use cases.

## Acquisition and activation

1. Update the Play listing around real tasks: workout planner, gym log, strength tracker, dumbbell workouts and bodyweight sessions. Avoid keyword stuffing and competitor trademarks in promotional metadata.
2. Capture actual screenshots: build a session → review a routine → copy/log a set → review progress. Show real functionality and clearly label any demo values.
3. Publish a small set of professionally reviewed routine JSON files through a public landing page after hosting/contact details are configured. Opening a routine always leads to review; it never starts a workout or overwrites data.
4. Run moderated closed tests with home beginners and gym regulars. Observe a first completed workout, not just a successful install.
5. Ask for reviews after repeated successful use through the platform review flow when implemented. Never offer rewards, force positive reviews, or interrupt active logging. No review prompt or marketing telemetry is added in 0.9.0.

## Success measures — proposed targets, not observed results

- At least 80% of moderated testers can save a routine without assistance.
- Median first-routine setup under three minutes in usability sessions.
- No lost or duplicated completed workouts in interruption/update tests.
- Measure D7/D28 training retention and routine-to-first-workout completion in a consented beta study. Do not claim retention uplift without a baseline and sufficient sample.
- Track crashes/ANRs using Play Console Android vitals after distribution. Do not invent current crash-free rates.
- Gate paid acquisition on acceptable retention and resolved release issues; current pricing/monetization decisions remain open.

## Roadmap with gates

**Before production:** complete Play account/contact/policy hosting, screenshots/feature graphic, license review, 16 KB runtime validation, TalkBack/large-font acceptance, real-workout usability and representative camera tests. Verify JSON export and imported-routine review on multiple document providers. Existing Play submission checklist remains applicable.

**Next reliability milestone:** implement full-history backup/restore with strict schema validation, preview, atomic transactions, rollback and duplicate handling. A routine file is not a history backup. Add paginated history and DB-level aggregates before claiming support for very large histories.

**After validation:** professional exercise-media content, substitutions with explicit movement/equipment metadata, optional effort tracking, adaptive multi-week programming with transparent rules, Health Connect and Wear OS where user demand supports them.

**Optional cloud stage:** identity, consent, data deletion, encrypted backup, sync outbox and conflict handling before social features. Start with a modular backend and managed database/object storage; scale only after measuring demand. Social feeds, subscriptions, public profiles and third-party analytics are not implemented or silently enabled by this release.
