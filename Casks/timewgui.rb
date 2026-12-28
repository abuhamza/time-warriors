cask "timewgui" do
  version "1.7.0"
  sha256 "59b2aa709b4c6d837dacf84706386bd11e115d69f66acf1d128589e587bb7503"

  url "https://github.com/abuhamza/time-warriors/releases/download/v#{version}/TimewGUI-#{version}.dmg"
  name "TimewGUI"
  desc "Compose Multiplatform desktop GUI for Timewarrior"
  homepage "https://github.com/abuhamza/time-warriors"

  depends_on formula: "timewarrior"

  app "TimewGUI.app"
end
