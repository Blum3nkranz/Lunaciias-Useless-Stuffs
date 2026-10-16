# Experiment regression captures

- `chronomatron-two-cell-note.json`: six user menu observations from 2026-10-16; one Aqua note highlights slots 15 and 24.
- `superpairs-second-card.json`: four user menu observations from 2026-10-17. The first automatic flip reveals slot 10; all remaining covers change from `Click any button!` to `Click a second button!`. These are menu snapshots collected by LUS, not raw network dumps. Subsequent memory-overlay-modified snapshots are intentionally excluded.

Only the experiment's 54 menu slots and relative process timestamps are kept; no account, chat or player inventory data. Native replay reconstructs the observed ItemStacks and checks the automatic second click. Cover packets with a competing remembered-item menu replacement are separately labeled synthetic tests. Passing a replay does not establish live Hypixel completion.

- `superpairs-matched-pair.json`: eight 2026-10-17 observations copied from the server-packet snapshot path. Slots 13 and 14 retain the same 148k XP reward after success while every other cover returns to `Click any button!`. Later timer-only updates reproduce the old timeout. No chat, account, or player inventory data is retained.
