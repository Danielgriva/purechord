import { bindings, defineConfig, exports } from "cf/config";
import * as entrypoint from "./src/index.ts" with { type: "cf-worker" };

export default defineConfig({
	worker: {
		name: "purechord",
		compatibilityDate: "2026-12-30",
		entrypoint,
		observability: {
			enabled: true,
			logs: { enabled: true },
			traces: { enabled: true, headSamplingRate: 0.05 },
			issues: { enabled: true },
		},
		exports: {
			StudioRoom: exports.durableObject({ storage: "sqlite" }),
		},
		env: {
			STUDIO_ROOM: bindings.durableObject({
				worker: "purechord",
				exportName: "StudioRoom",
			}),
			TURN_KEY_ID: bindings.secret(),
			TURN_KEY_API_TOKEN: bindings.secret(),
			GITHUB_RELEASES_URL: bindings.text(
				"https://github.com/Danielgriva/purechord/releases/latest",
			),
		},
	},
});
