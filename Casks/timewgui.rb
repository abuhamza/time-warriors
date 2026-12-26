cask "timewgui" do
  version "1.5.0"
  sha256 "43521395d9efb0edd6050fa13521a74d3dbe9fbf128edf92c5cdd6a41fc8f47b"

  url "https://github.com/abuhamza/time-warriors/releases/download/v#{version}/TimewGUI-#{version}.dmg"
  name "TimewGUI"
  desc "Compose Multiplatform desktop GUI for Timewarrior"
  homepage "https://github.com/abuhamza/time-warriors"

  depends_on formula: "timewarrior"

  app "TimewGUI.app"
end
