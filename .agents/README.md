# Shared setup for AI coding tools

What every tool can use is here. A tool that looks elsewhere gets a symlink, so that there is only one copy to edit.

| Edit this | Symlink to it |
|---|---|
| `CLAUDE.md`, the instructions | `AGENTS.md` |
| `.agents/skills/`, one folder per skill | `.claude/skills` |

- A new skill needs no new link: `.claude/skills` links to the whole folder.
- Edit the file itself, not the symlink: some tools refuse to write through one.
- What only one tool understands, such as `.claude/settings.json`, stays in the folder of that tool.
- On Windows, Git only creates symlinks with Developer Mode on and `git config core.symlinks true`. Otherwise they are
  text files that contain the path.
