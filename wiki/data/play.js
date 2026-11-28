// Isle of Souls Play page settings.
//
// After building the client (tools/client/build.ps1), upload tools/client/build/IsleOfSouls-Windows.zip
// somewhere friends can download it without an account (a Google Drive or Dropbox share link) and paste
// the link into downloadUrl. Until then the page says the download is coming soon.
// Keep the link inside the group: the zip contains the game client.
window.PLAY = {
  downloadUrl: "",
  version: "1.0.0",
  sizeMb: 67,
  // Where players ask for help (a Discord invite or channel link); leave empty to hide the line.
  helpUrl: "",
  helpLabel: "the event Discord",
};
