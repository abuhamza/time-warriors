cask "timewgui" do
  version "1.8.0"
  sha256 "11dbaba66f654cbaea32a05800216a7c3cd0ff37c97ee646e8584fc1cfee5008"

  url "https://github.com/abuhamza/time-warriors/releases/download/v#{version}/TimewGUI-#{version}.dmg"
  name "TimewGUI"
  desc "Compose Multiplatform desktop GUI for Timewarrior"
  homepage "https://github.com/abuhamza/time-warriors"

  depends_on formula: "timewarrior"

  app "TimewGUI.app"
end
