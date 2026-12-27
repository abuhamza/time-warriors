cask "timewgui" do
  version "1.6.0"
  sha256 "31d6e9d6ad506b122263e745ba43353a59557c8741f0194d70756086724cb8aa"

  url "https://github.com/abuhamza/time-warriors/releases/download/v#{version}/TimewGUI-#{version}.dmg"
  name "TimewGUI"
  desc "Compose Multiplatform desktop GUI for Timewarrior"
  homepage "https://github.com/abuhamza/time-warriors"

  depends_on formula: "timewarrior"

  app "TimewGUI.app"
end
