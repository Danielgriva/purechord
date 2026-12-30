import { env } from "cloudflare:workers";
import { StudioRoom } from "./room.ts";
import { renderWebCompanionHtml } from "./webCompanion.ts";

export { StudioRoom };

const ROOM_HASH_PATTERN = /^[a-zA-Z0-9_-]{4,64}$/;
const FALLBACK_ICE_SERVERS = [
	{
		urls: [
			"stun:stun.cloudflare.com:3478",
			"stun:stun.cloudflare.com:443",
			"stun:stun.l.google.com:19302",
		],
	},
];

// Reused across warm isolate requests per Cloudflare Realtime TURN guidance.
let turnCookie: string | undefined;

interface IceServerEntry {
	urls: string | Array<string>;
	username?: string;
	credential?: string;
}

interface IceServerResponse {
	iceServers: Array<IceServerEntry>;
}

interface IceServerRequestBody {
	roomHash?: string;
}

function corsHeaders(request: Request): Headers {
	const headers = new Headers();
	const origin = request.headers.get("Origin");
	headers.set("Access-Control-Allow-Origin", origin ?? "*");
	headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
	headers.set("Access-Control-Allow-Headers", "Content-Type");
	return headers;
}

async function handleIceServers(request: Request): Promise<Response> {
	const headers = corsHeaders(request);
	headers.set("Content-Type", "application/json");
	headers.set("Cache-Control", "no-store");

	let roomHash = "";
	try {
		const body = await request.json<IceServerRequestBody>();
		if (typeof body.roomHash === "string") {
			roomHash = body.roomHash.trim();
		}
	} catch {
		return new Response(JSON.stringify({ error: "Invalid JSON body" }), {
			status: 400,
			headers,
		});
	}

	if (!ROOM_HASH_PATTERN.test(roomHash)) {
		return new Response(JSON.stringify({ error: "Invalid room identifier" }), {
			status: 400,
			headers,
		});
	}

	const keyId = env.TURN_KEY_ID;
	const apiToken = env.TURN_KEY_API_TOKEN;
	if (!keyId || !apiToken) {
		return new Response(
			JSON.stringify({
				iceServers: FALLBACK_ICE_SERVERS,
				turnEnabled: false,
				ttl: 3600,
			}),
			{ status: 200, headers },
		);
	}

	const reqHeaders: Record<string, string> = {
		Authorization: `Bearer ${apiToken}`,
		"Content-Type": "application/json",
	};
	if (turnCookie) {
		reqHeaders["Cookie"] = turnCookie;
	}

	try {
		const turnRes = await fetch(
			`https://rtc.live.cloudflare.com/v1/turn/keys/${keyId}/credentials/generate-ice-servers`,
			{
				method: "POST",
				headers: reqHeaders,
				body: JSON.stringify({
					ttl: 86_400,
					customIdentifier: `room_${roomHash.slice(0, 16)}`,
				}),
			},
		);

		const setCookie = turnRes.headers.get("Set-Cookie");
		if (setCookie) {
			turnCookie = setCookie.split(";")[0];
		}

		if (!turnRes.ok) {
			console.warn(
				JSON.stringify({
					event: "turn_credential_error",
					status: turnRes.status,
				}),
			);
			return new Response(
				JSON.stringify({
					iceServers: FALLBACK_ICE_SERVERS,
					turnEnabled: false,
					ttl: 3600,
				}),
				{ status: 200, headers },
			);
		}

		const data = await turnRes.json<IceServerResponse>();
		return new Response(
			JSON.stringify({
				iceServers: data.iceServers,
				turnEnabled: true,
				ttl: 86_400,
			}),
			{ status: 200, headers },
		);
	} catch (error) {
		console.error(
			JSON.stringify({
				event: "turn_fetch_exception",
				message: error instanceof Error ? error.message : String(error),
			}),
		);
		return new Response(
			JSON.stringify({
				iceServers: FALLBACK_ICE_SERVERS,
				turnEnabled: false,
				ttl: 3600,
			}),
			{ status: 200, headers },
		);
	}
}

export default {
	async fetch(request: Request): Promise<Response> {
		const url = new URL(request.url);

		if (request.method === "OPTIONS") {
			return new Response(null, { status: 204, headers: corsHeaders(request) });
		}

		if (url.pathname === "/health") {
			return Response.json({
				ok: true,
				service: "purechord",
				version: "1.0.0",
			});
		}

		if (url.pathname === "/api/ice-servers" && request.method === "POST") {
			return handleIceServers(request);
		}

		if (url.pathname.startsWith("/ws/room/")) {
			const roomHash = decodeURIComponent(url.pathname.slice("/ws/room/".length)).trim();
			if (!ROOM_HASH_PATTERN.test(roomHash)) {
				return Response.json({ error: "Invalid room identifier" }, { status: 400 });
			}
			const stub = env.STUDIO_ROOM.getByName(roomHash);
			return stub.fetch(request);
		}

		if (url.pathname === "/" || url.pathname === "/join") {
			const html = renderWebCompanionHtml(env.GITHUB_RELEASES_URL);
			return new Response(html, {
				status: 200,
				headers: {
					"Content-Type": "text/html; charset=utf-8",
					"Cache-Control": "public, max-age=60",
				},
			});
		}

		return Response.json({ error: "Not found" }, { status: 404 });
	},
} satisfies ExportedHandler;
