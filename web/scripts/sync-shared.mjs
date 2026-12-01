// Copies the shared contracts into the web app so they can be bundled:
//   ../shared/formations.json  -> lib/generated/formations.json
//   ../worker/src/types.ts     -> lib/generated/api-types.ts
import { copyFileSync, mkdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const out = join(root, "lib", "generated");
mkdirSync(out, { recursive: true });
copyFileSync(join(root, "..", "shared", "formations.json"), join(out, "formations.json"));
copyFileSync(join(root, "..", "worker", "src", "types.ts"), join(out, "api-types.ts"));
console.log("Synced shared files into lib/generated/");
