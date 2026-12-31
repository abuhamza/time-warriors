cask "timewgui" do
  version "1.9.0"
  sha256 "5b693430d3b0eec29e7740a59071ec18ef036b3c1342871a1907bce84be084e1"

  url "https://github.com/abuhamza/time-warriors/releases/download/v#{version}/TimewGUI-#{version}.dmg"
  name "TimewGUI"
  desc "Compose Multiplatform desktop GUI for Timewarrior"
  homepage "https://github.com/abuhamza/time-warriors"

  depends_on formula: "timewarrior"

  app "TimewGUI.app"
end
