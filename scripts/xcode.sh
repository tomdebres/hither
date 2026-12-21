# xcode.sh: the Xcode this repo builds with, and the oldest OS its apps run
# on. From devkit's templates/xcode.sh: don't edit it here. Each year's new
# Xcode and OS is one devkit commit, which kit-install --update brings in, and
# scripts/xcode-pin.mjs (a ./verify --fast step) then holds the repo to it.
#
# Sourced, never run. ./verify's full steps and every script that runs
# xcodebuild source it first:
#   . scripts/xcode.sh
# It exports DEVELOPER_DIR, so xcodebuild, xcrun and simctl use this Xcode
# whatever xcode-select names (other projects on the Mac may need another).
# A DEVELOPER_DIR the caller set wins, and is named on stderr.
#
# The minimums are each OS's latest release: every app on the latest OS. A
# deployment target below one fails scripts/xcode-pin.mjs, unless its line
# says why:
#   # xcode-pin: allow below-minimum: <why>
# An empty minimum is not checked.
XCODE_PIN=/Applications/Xcode-27.2.0.app/Contents/Developer
MIN_IOS=27.0
MIN_WATCHOS=27.0
MIN_TVOS=27.0
MIN_MACOS=
MIN_VISIONOS=

# Checked before it's exported: a DEVELOPER_DIR naming a missing Xcode breaks
# git itself (xcrun git) for whatever runs after.
if [ ! -d "${DEVELOPER_DIR:-$XCODE_PIN}" ]; then
  if [ -n "${DEVELOPER_DIR-}" ]; then
    echo "xcode.sh: no Xcode at $DEVELOPER_DIR, the DEVELOPER_DIR you set: this repo builds with $XCODE_PIN" >&2
  else
    echo "xcode.sh: no Xcode at $XCODE_PIN, the one this repo builds with: install it there" >&2
  fi
  return 1 2>/dev/null || exit 1
fi
export DEVELOPER_DIR="${DEVELOPER_DIR:-$XCODE_PIN}"
[ "$DEVELOPER_DIR" = "$XCODE_PIN" ] || echo "xcode.sh: building with $DEVELOPER_DIR, the DEVELOPER_DIR you set, not the pinned $XCODE_PIN" >&2
