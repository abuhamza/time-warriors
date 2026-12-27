cask "timewgui" do
  version "1.5.1"
  sha256 "9d356099c8a4f704124a90c10346091a689b64d8576cb30f5cc7a550378d84df"

  url "https://github.com/abuhamza/time-warriors/releases/download/v#{version}/TimewGUI-#{version}.dmg"
  name "TimewGUI"
  desc "Compose Multiplatform desktop GUI for Timewarrior"
  homepage "https://github.com/abuhamza/time-warriors"

  depends_on formula: "timewarrior"

  app "TimewGUI.app"
end
