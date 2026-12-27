# Quick Pitch.io

**[quick-pitch-io.netlify.app](https://quick-pitch-io.netlify.app/)** introduces the app and always links to the newest release. Its page is in `landing`. To update it, deploy that folder to Netlify; there is nothing to build.

The Kotlin Multiplatform app (Android, iPhone, desktop and web) is in [`kmp`](kmp/README.md). The original Next.js version is in this folder.

**[Download for Android or iPhone](https://github.com/JasperRosales/quick-pitch.io/releases/latest)** (iPhone needs [a few extra steps](kmp/README.md#install-it-on-an-iphone))

## Next.js version

This is a Next.js template with shadcn/ui.

### Adding components

To add components to your app, run the following command:

```bash
npx shadcn@latest add button
```

This will place the ui components in the `components` directory.

### Using components

To use the components in your app, import them as follows:

```tsx
import { Button } from "@/components/ui/button";
```
