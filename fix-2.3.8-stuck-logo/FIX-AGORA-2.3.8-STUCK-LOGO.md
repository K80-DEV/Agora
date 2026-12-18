# Fix Agora 2.3.8 stuck on its logo

Agora 2.3.8 can hang on its splash logo when a specific app language is set. Setting Language to System Default and fully closing Agora fixes it. One command in Termux walks you through it, without deleting your chats.

## Before you start

1. Install [Termux](https://termux.dev) and either [Shevery](https://github.com/HmnDev-Tech/shevery/releases/latest) or Shizuku.
2. Open Shevery or Shizuku and start its service, following the steps in the app. The service stops when the phone reboots.
3. Let any reply, export or running task in Agora finish.

No computer or root is needed. A fresh Termux install is fine, because the script sets up the rest.

## Run the fix

1. Copy the whole command at the end of this guide.
2. Paste it into Termux and press Enter. It creates the script, checks that it copied correctly, and runs it.
3. If Shevery or Shizuku asks, allow Termux.
4. Type `y` to continue. Agora opens for about 10 seconds, then Termux comes back.
5. If the bug is found, press Enter. Agora opens past the stuck logo.
6. In Agora, go to **Settings > Language** and choose **System Default**. If Agora offers **Restart**, don't tap it.
7. Return to Termux and press Enter. The script fully closes Agora and tests a fresh start.

Leave Agora on System Default until a fixed version is out.

## Need a different language?

Keep your language and open Agora this way each time. It changes no settings, and the logo sticks again once Agora is fully closed.

```bash
bash ~/agora-fix.sh --open
```

## If something goes wrong

| Message | What to do |
| --- | --- |
| `agora-fix.sh: FAILED` | The command didn't copy completely. Copy all of it and paste again. |
| Couldn't find Shevery or Shizuku | Install one of them and start its service, then run the script again. |
| Not connected yet | Check that the service is running and Termux is allowed, then press Enter. |
| This workaround is for 2.3.8 only | You have another version, so nothing was changed. |
| Agora closed itself during startup | That is a different problem. Report it to the developer. |

To run the script again later, use `bash ~/agora-fix.sh`.

## What it does and does not do

- It downloads `unzip` or `curl` only if Termux lacks them. It takes the shell files it needs from the installed Shevery or Shizuku app.
- It force stops and reopens Agora, and checks Agora's startup log for the bug.
- It does not uninstall or downgrade Agora, clear its data, or read chats.
- It cannot install Shevery, start its service, or change Agora's language for you. Android keeps those steps with the person using the phone.

**Do not downgrade to 2.3.7 over 2.3.8.** The older version cannot open the upgraded database, and the **Clear database** button it offers deletes all chats.

**Tested:** 17 scenarios on a simulated phone. The script itself has not yet been run on a real one.

## The full command

```bash
cat > ~/agora-fix.sh <<'AGORA_FIX_END'
# agora-fix.sh - unofficial workaround for Agora 2.3.8 hanging on its splash logo.
#
# Needs: Android, Termux, and Shevery (or Shizuku) with its service running.
# No computer and no root.
#
# Usage:
#   bash ~/agora-fix.sh           guided fix
#   bash ~/agora-fix.sh --open    just open a stuck Agora, change nothing
#   bash ~/agora-fix.sh --force   run even if Agora is not version 2.3.8
#   bash ~/agora-fix.sh --help
#
# What it does: checks for the bug, opens Agora past the stuck logo, asks YOU to
# set Language to System Default, then fully closes Agora and checks the result.
# What it never does: uninstall, downgrade, clear data, or read your chats.
set -u

AGORA=com.newoether.agora
BAD_VERSION=2.3.8
SHEVERY=com.hamondev.shevery
SHIZUKU=moe.shizuku.privileged.api
SHEVERY_PAGE=https://github.com/HmnDev-Tech/shevery/releases/latest
SHEVERY_API=https://api.github.com/repos/HmnDev-Tech/shevery/releases/latest
WORK="$HOME/.agora-fix"
LOG="$HOME/agora-fix.log"
RISH=""
FOUND=0
MODE=fix
FORCE=0
TMP=""

say()  { printf '%s\n' "$*"; }
step() { printf '\n== %s\n' "$*"; }
note() { printf '%s\n' "$*" >> "$LOG"; }
die()  { printf '\nSTOPPED: %s\n' "$1" >&2; shift
         for line in "$@"; do printf '  %s\n' "$line" >&2; done
         note "stopped"; exit 1; }
cleanup() { if [ -n "$TMP" ]; then rm -rf "$TMP"; fi; }
trap cleanup EXIT
trap 'printf "\nCancelled.\n"; exit 130' INT TERM

for arg in "$@"; do
  case "$arg" in
    --open)  MODE=open ;;
    --force) FORCE=1 ;;
    -h|--help) sed -n '1,15p' "$0" 2>/dev/null | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) printf 'Unknown option: %s (try --help)\n' "$arg" >&2; exit 2 ;;
  esac
done

# Answers come from the keyboard, even when the script is piped into bash.
if [ -t 0 ]; then exec 3<&0
elif { exec 3</dev/tty; } 2>/dev/null; then :
else printf 'This script asks questions, so run it in a normal Termux window.\n' >&2; exit 1
fi
pause() { printf '\n%s ' "${1:-Press Enter to continue.}"; IFS= read -r _ <&3 || exit 1; }
ask() { # ask "question" -> success on yes
  local answer
  while :; do
    printf '\n%s [y/n] ' "$1"
    IFS= read -r answer <&3 || exit 1
    case "$answer" in [Yy]*) return 0 ;; [Nn]*) return 1 ;; esac
  done
}

# ---------------------------------------------------------------- environment
check_termux() {
  case "${PREFIX:-}" in
    */com.termux/files/usr) ;;
    *) die "This needs to run inside Termux." "Open the Termux app and run it there." ;;
  esac
  if [ "$(id -u)" = 0 ]; then die "Don't run this as root." "Open a normal Termux window."; fi
  mkdir -p "$WORK" || die "Can't write to the Termux home folder. Is storage full?"
  : > "$LOG"
  TMP=$(mktemp -d "$WORK/tmp.XXXXXX") || die "Can't create a temporary folder. Is storage full?"
  note "agora-fix, Android $(getprop ro.build.version.release), $(getprop ro.product.model)"
}

need_tool() { # need_tool command package
  command -v "$1" >/dev/null 2>&1 && return 0
  say "Installing $2..."
  { apt-get update && apt-get install -y -o Dpkg::Options::=--force-confold "$2"; } \
    >"$TMP/apt.log" 2>&1
  command -v "$1" >/dev/null 2>&1 && return 0
  tail -n 5 "$TMP/apt.log" >&2
  return 1
}

# ----------------------------------------------------------------- rish setup
apk_path() { # base APK of an installed package, or nothing
  env -u LD_PRELOAD -u LD_LIBRARY_PATH /system/bin/pm path "$1" </dev/null 2>/dev/null \
    | tr -d '\r' | sed -n 's/^package://p' | grep -m 1 'base\.apk$'
}

unpack_rish() { # unpack_rish file.apk
  local out="$TMP/unpack"
  rm -rf "$out"; mkdir -p "$out"
  unzip -o -q -j "$1" assets/rish assets/rish_shizuku.dex -d "$out" >/dev/null 2>&1
  use_rish "$out"
}

use_rish() { # private copy of a folder's shell files; Android 14+ refuses a writable dex
  local dest="$WORK/shell-$((FOUND + 1))"
  if [ ! -s "$1/rish" ] || [ ! -s "$1/rish_shizuku.dex" ]; then return 1; fi
  mkdir -p "$dest" && cp "$1/rish" "$1/rish_shizuku.dex" "$dest/" \
    && chmod 500 "$dest/rish" && chmod 400 "$dest/rish_shizuku.dex" || return 1
  FOUND=$((FOUND + 1))
}

download_rish() {
  need_tool curl curl || return 1
  local url
  url=$(curl -fsSL --retry 2 --connect-timeout 15 "$SHEVERY_API" 2>/dev/null \
    | grep -o 'https://github\.com/HmnDev-Tech/shevery/releases/download/[^"]*\.apk' | head -n 1)
  [ -n "$url" ] || return 1
  say "Downloading Shevery's shell files from its official GitHub release..."
  curl -fL --retry 2 --connect-timeout 15 --progress-bar -o "$TMP/shevery.apk" "$url" || return 1
  unpack_rish "$TMP/shevery.apk"
}

find_rish() { # puts every usable copy in $WORK/shell-N
  local pkg apk file
  FOUND=0
  rm -rf "$WORK"/shell-*
  if need_tool unzip unzip; then
    for pkg in $SHEVERY $SHIZUKU; do
      apk=$(apk_path "$pkg")
      if [ -n "$apk" ] && unpack_rish "$apk"; then
        say "Found installed app: $pkg"; note "shell files from $pkg"
      fi
    done
  else
    say "Couldn't install unzip. Looking for exported shell files instead."
  fi
  [ "$FOUND" -gt 0 ] && return 0
  while IFS= read -r file; do
    if use_rish "$(dirname "$file")"; then
      say "Found exported shell files: $(dirname "$file")"; note "shell files from export"
    fi
  done < <(find "$HOME" /sdcard/Download /sdcard/Documents -maxdepth 4 -type f -name rish \
             -not -path "$WORK/*" 2>/dev/null)
  [ "$FOUND" -gt 0 ] && return 0
  if command -v unzip >/dev/null 2>&1 && download_rish; then note "shell files from download"; return 0; fi
  return 1
}

remote() { # run one command string as the ADB shell user
  RISH_APPLICATION_ID=com.termux timeout "${2:-90}" sh "$RISH" -c "$1" </dev/null 2>&1 | tr -d '\r'
}

connect() {
  step "Connecting to Shevery or Shizuku"
  if ! find_rish; then
    command -v termux-open-url >/dev/null 2>&1 && termux-open-url "$SHEVERY_PAGE" >/dev/null 2>&1
    die "Couldn't find Shevery or Shizuku." \
      "1. Install Shevery ($SHEVERY_PAGE) or Shizuku." \
      "2. Start its service using the steps in the app." \
      "3. Run this script again." \
      "Already installed? Export its terminal (rish) files to Download," \
      "run termux-setup-storage in Termux, then run this script again."
  fi
  local try out
  for try in 1 2 3 4; do
    for RISH in "$WORK"/shell-*/rish; do
      out=$(remote id 60)
      case "$out" in
        *"uid=2000("*|*"uid=0("*) say "Connected."; note "connected"; return 0 ;;
      esac
      note "connect try $try: $(printf '%s' "$out" | tail -n 1)"
    done
    [ "$try" = 4 ] && break
    say ""
    say "Not connected yet. The answer was:"
    printf '%s\n' "${out:-(no answer)}" | tail -n 3 | sed 's/^/  /'
    say ""
    say "Check these in the Shevery or Shizuku app:"
    say "  - Its service is running. It stops when the phone reboots."
    say "  - Termux is allowed in its list of apps."
    say "  - Battery limits are off for Termux and that app."
    pause "Come back here and press Enter to try again."
  done
  die "Couldn't connect to Shevery or Shizuku." "Fix the message shown above, then run this script again."
}

# ---------------------------------------------------------------------- Agora
check_agora() {
  step "Checking Agora"
  local info version
  info=$(remote "dumpsys package $AGORA | grep -m 1 versionName=")
  version=$(printf '%s\n' "$info" | sed -n 's/.*versionName=\([^ ]*\).*/\1/p' | head -n 1)
  [ -n "$version" ] || die "Agora isn't installed, or its version couldn't be read." "Expected package: $AGORA"
  say "Found Agora $version."
  note "agora $version"
  if [ "$version" != "$BAD_VERSION" ] && [ "$FORCE" = 0 ]; then
    say "This workaround is for $BAD_VERSION only, so nothing was changed."
    say "If $version hangs the same way, run again with --force."
    exit 0
  fi
}

# Fully close Agora, start it, and watch its log. Everything runs in ONE remote
# command because Termux is in the background while Agora is on screen.
fresh_start() {
  local out
  out=$(remote "
P=$AGORA
am force-stop \$P 2>&1 | cat
n=0; while [ -n \"\$(pidof \$P)\" ] && [ \$n -lt 10 ]; do sleep 1; n=\$((n+1)); done
echo \"FIX_LEFT=[\$(pidof \$P)]\"
am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n \$P/.MainActivity 2>&1 | cat
sleep 10
A=\$(pidof \$P); A=\${A%% *}
echo \"FIX_PID=[\$A]\"
if [ -n \"\$A\" ]; then
  echo \"FIX_LINES=[\$(logcat -d --pid=\$A 2>/dev/null | grep -c .)]\"
  echo \"FIX_RESTARTS=[\$(logcat -d --pid=\$A 2>/dev/null | grep -c 'Schedule relaunch activity: $AGORA.MainActivity')]\"
fi
am start -n com.termux/.app.TermuxActivity 2>&1 | cat
echo FIX_DONE")
  printf '%s\n' "$out" | grep '^FIX_' >> "$LOG"
  field() { printf '%s\n' "$out" | sed -n "s/^$1=\[\(.*\)\]\$/\1/p" | head -n 1; }
  RESULT=unknown
  case "$out" in *FIX_DONE*) ;; *) note "incomplete run"; return ;; esac
  if [ -n "$(field FIX_LEFT)" ]; then RESULT=notclosed
  elif [ -z "$(field FIX_PID)" ]; then RESULT=crashed
  elif [ "$(field FIX_LINES)" = 0 ]; then RESULT=unknown
  elif [ "$(field FIX_RESTARTS)" = 0 ]; then RESULT=clean
  elif [ -n "$(field FIX_RESTARTS)" ]; then RESULT=bug
  fi
  note "result $RESULT"
}

open_past_logo() { # a second launch in the same process skips the bad restart
  remote "am start -n $AGORA/.MainActivity 2>&1 | cat; sleep 8
am start -f 0x10008000 -n $AGORA/.MainActivity 2>&1 | cat" >/dev/null
}

explain_failure() {
  case "$RESULT" in
    crashed)   die "Agora closed itself during startup. That's a different problem." \
                 "This workaround won't help. Don't clear its data; report it to the developer." ;;
    notclosed) die "Android wouldn't close Agora." \
                 "Use Settings > Apps > Agora > Force stop, then run this script again." ;;
  esac
}

confirm_opened() {
  if ask "Did Agora open normally that time, with no stuck logo?"; then
    note "user: opened"
    step "Done"
    say "Leave Agora's language on System Default until a fixed version is out."
    say "If it hangs again, run: bash ~/agora-fix.sh"
    exit 0
  fi
  note "user: stuck"
}

# ----------------------------------------------------------------------- main
say "Agora $BAD_VERSION splash-hang workaround (unofficial)"
check_termux
connect

if [ "$MODE" = open ]; then
  step "Opening Agora"
  say "Agora will appear, then reload after about 8 seconds."
  open_past_logo
  say "Done. Swiping Agora away will bring the stuck logo back."
  exit 0
fi

check_agora
say ""
say "This closes and reopens Agora a few times. It won't delete anything."
say "Let any reply, export or running task finish first."
ask "Continue?" || { say "Nothing was changed."; exit 0; }

step "Testing a fresh start"
say "Agora will open for about 10 seconds, then Termux comes back."
say "Watch whether the logo gets stuck."
sleep 3
fresh_start
explain_failure
if [ "$RESULT" = clean ]; then
  say "The bug wasn't triggered: Agora didn't restart its screen."
  confirm_opened
  die "Agora is stuck, but not because of the language bug." \
    "This workaround won't help. Report it, and include $LOG"
elif [ "$RESULT" = bug ]; then
  say "Found the bug: Agora restarted its screen behind the logo."
else
  say "Couldn't read Agora's log, so the script can't confirm the bug."
  confirm_opened
fi

for attempt in 1 2 3; do
  step "Change the language (try $attempt of 3)"
  say "Read this first, because Agora will cover this screen:"
  say "  1. Wait about 10 seconds for Agora to get past the logo."
  say "  2. In Agora, open Settings > Language."
  say "  3. Choose System Default (the first option)."
  say "     Already selected? Pick another language, then System Default."
  say "  4. If Agora offers Restart, DON'T tap it."
  say "  5. Come back to Termux."
  pause "Press Enter to open Agora."
  open_past_logo
  pause "Finished in Agora? Press Enter to test it."

  step "Closing Agora fully and testing again"
  say "Agora will open for about 10 seconds, then Termux comes back."
  sleep 3
  fresh_start
  explain_failure
  case "$RESULT" in
    clean) say "The screen restart is gone."; confirm_opened
           die "The language bug is cleared, but Agora is still stuck." \
             "Something else is wrong. Report it, and include $LOG" ;;
    bug)   say "Agora is still restarting its screen, so the change didn't save." ;;
    *)     say "Couldn't read Agora's log."; confirm_opened ;;
  esac
done

die "It's still not fixed after 3 tries. Your Agora data hasn't been deleted." \
  "You can still open Agora with: bash ~/agora-fix.sh --open" \
  "Report it to the developer and include $LOG"
AGORA_FIX_END
echo "4a6bce0d3be6c712487fb900a8045eaaf48fd0edcfb00c065cfda5a226dea427  $HOME/agora-fix.sh" | sha256sum -c - && bash ~/agora-fix.sh
```
