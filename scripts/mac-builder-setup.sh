#!/bin/bash
# Turns a Mac into the iPhone builder for RidePlan, reachable over SSH from the
# developer PC. Run it once, in Terminal, from an admin account:
#
#   curl -fsSL https://raw.githubusercontent.com/NanuNic9379/RidePlan/main/scripts/mac-builder-setup.sh | bash
#
# It asks for the Mac password once (sudo). What it does:
#   1. turns on Remote Login (SSH) and lets the PC's build key in (key only, no password);
#   2. keeps the Mac awake on power so builds and SSH are not cut;
#   3. installs the Xcode command line tools, Homebrew, Java 21 and the GitHub CLI;
#   4. opens Xcode in the App Store if it is missing (it needs your Apple ID: the only
#      step you do by hand).
# The GitHub Actions runner is installed afterwards over SSH from the PC.
set -euo pipefail

PC_KEY='ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIC6svExAMuwy5mJQe0SSq/62t7u+tfGXiL0IX9KNvfxB rideplan-builder'

say() { printf '\n\033[1m==> %s\033[0m\n' "$1"; }

[ "$(uname)" = Darwin ] || { echo "Run this on the Mac."; exit 1; }

say "Mac password, once, for the system settings"
sudo -v
# Keep sudo alive until the script ends (Homebrew asks again otherwise).
while true; do sudo -n true; sleep 50; kill -0 "$$" 2>/dev/null || exit; done 2>/dev/null &

say "Remote Login (SSH)"
if ! sudo systemsetup -setremotelogin on >/dev/null 2>&1 \
   && ! sudo launchctl enable system/com.openssh.sshd 2>/dev/null; then
  :
fi
sudo launchctl bootstrap system /System/Library/LaunchDaemons/ssh.plist 2>/dev/null || true
if nc -z localhost 22 2>/dev/null; then
  echo "SSH is on."
else
  echo "macOS did not let the script turn SSH on. In the window that opens, switch on"
  echo "'Remote Login' (Accesso remoto), then come back here and press Enter."
  open "x-apple.systempreferences:com.apple.Sharing-Settings.extension" || true
  read -r _ </dev/tty
fi

say "Build key from the PC"
mkdir -p ~/.ssh && chmod 700 ~/.ssh
touch ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys
grep -qF "$PC_KEY" ~/.ssh/authorized_keys || echo "$PC_KEY" >> ~/.ssh/authorized_keys
# Key only: no password logins over SSH.
sudo tee /etc/ssh/sshd_config.d/100-rideplan.conf >/dev/null <<'EOF'
PasswordAuthentication no
KbdInteractiveAuthentication no
EOF

say "Stay awake on power"
sudo pmset -c sleep 0 disksleep 0 displaysleep 10 womp 1 autorestart 1

say "Xcode command line tools"
if ! xcode-select -p >/dev/null 2>&1; then
  touch /tmp/.com.apple.dt.CommandLineTools.installondemand.in-progress
  CLT=$(softwareupdate -l 2>/dev/null | grep -E '\*.*Command Line Tools' | tail -1 | sed 's/^.*Label: //; s/^ *\* *//')
  if [ -n "$CLT" ]; then sudo softwareupdate -i "$CLT" --verbose; else xcode-select --install || true; fi
  rm -f /tmp/.com.apple.dt.CommandLineTools.installondemand.in-progress
fi

say "Homebrew"
if ! command -v brew >/dev/null && [ ! -x /opt/homebrew/bin/brew ] && [ ! -x /usr/local/bin/brew ]; then
  NONINTERACTIVE=1 /bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
fi
BREW=$( [ -x /opt/homebrew/bin/brew ] && echo /opt/homebrew/bin/brew || echo /usr/local/bin/brew )
eval "$($BREW shellenv)"
grep -q 'brew shellenv' ~/.zprofile 2>/dev/null || echo "eval \"\$($BREW shellenv)\"" >> ~/.zprofile

say "Java 21, GitHub CLI, xcodes"
brew install --quiet gh xcodes
brew install --quiet --cask temurin@21

say "Xcode"
if [ -d /Applications/Xcode.app ] || ls -d /Applications/Xcode*.app >/dev/null 2>&1; then
  XC=$(ls -d /Applications/Xcode*.app | sort | tail -1)
  sudo xcode-select -s "$XC/Contents/Developer"
  sudo xcodebuild -license accept
  sudo xcodebuild -runFirstLaunch
  xcodebuild -downloadPlatform iOS || true
  echo "Xcode ready: $("$XC/Contents/Developer/usr/bin/xcodebuild" -version | head -1)"
else
  echo "Xcode is missing: the App Store opens on it. Install it with your Apple ID,"
  echo "open it once, then tell Claude: the rest is done from the PC."
  open "macappstore://apps.apple.com/app/id497799835" || true
fi

say "Done. Tell Claude these lines:"
echo "user: $(whoami)"
echo "name: $(scutil --get LocalHostName 2>/dev/null).local"
echo "ip:   $(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || echo unknown)"
echo "macOS $(sw_vers -productVersion), $(uname -m)"
