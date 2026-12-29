# Tools: Icons

A pretty simple script to render SVG and PNG icons based on basic configuration (found in
`icons.json`). The icons themselves are pulled from [pixelarticons][1], or local custom icons.

## Usage

Run `npm install`, and render with `npm run render`.

To use Pro icons, upgrade `node_modules/pixelarticons` first:

```bash
PIXELARTICONS_LICENSE_KEY="your-key" npm run icons:upgrade
```

In Fish shell:

```fish
env PIXELARTICONS_LICENSE_KEY="your-key" npm run icons:upgrade
```

If `PIXELARTICONS_LICENSE_KEY` is already exported in your shell (for example in `~/.zshrc`, or
`set -gx PIXELARTICONS_LICENSE_KEY "your-key"` in `~/.config/fish/config.fish`), just run
`npm run icons:upgrade`.

[1]: https://www.npmjs.com/package/pixelarticons
