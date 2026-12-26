# Sourced: the Studio's queue for heavy runs (devkit's bin/heavy; its header has the why). Two at a time and at most
# six simulators open (DECISIONS 441).
#
#   heavy_turn <label>   waits for this script's turn, which lasts until it ends. A script started inside a turn is
#                        part of it and doesn't wait (HEAVY_RUN). Call it after the full-speed re-exec, and before any
#                        trap on TERM, so a waiting run can be stopped at once.
#
# It asks for the simulators the Apple TV suite opens, less those open already. Without the tool (CI, another Mac) it does
# nothing, and the tool itself lets a run go ahead rather than stop it.
#
# $hither_sims: those simulators, by name: the suite runs in a part on each (DECISIONS 444), and anything smaller on the first.
# HITHER_TVOS_SIMULATOR names one instead.
hither_sims=${HITHER_TVOS_SIMULATOR:-heerr-m7 hither-tiles hither-tiles-2}
heavy_turn() {
  heavy=$HOME/.local/bin/heavy
  [ -x "$heavy" ] || return 0
  booted=$(xcrun simctl list devices booted 2>/dev/null || true)
  heavy_sims=0
  for sim in $hither_sims; do
    grep -qF " $sim (" <<<"$booted" || heavy_sims=$((heavy_sims + 1))
  done
  HEAVY_RUN=$("$heavy" --sims "$heavy_sims" --label "$1" --for $$) || return 0
  export HEAVY_RUN
}
