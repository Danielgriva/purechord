import { env } from "cloudflare:workers";
import { StudioRoom } from "./room.ts";
import type { IceServerEntry, TurnResult } from "./room.ts";
import { renderWebCompanionHtml } from "./webCompanion.ts";

export { StudioRoom };

const ROOM_HASH_PATTERN = /^[a-zA-Z0-9_-]{4,64}$/;
const FALLBACK_ICE_SERVERS: Array<IceServerEntry> = [
	{
		urls: [
			"stun:stun.cloudflare.com:3478",
			"stun:stun.cloudflare.com:443",
			"stun:stun.l.google.com:19302",
		],
	},
];

// Warm isolate cache (eliminates subrequest latency across all edge PoPs).
let isolateTurnCache: {
	iceServers: Array<IceServerEntry>;
	expiresAt: number;
} | null = null;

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

async function fetchTurnWithHardTimeout(roomHash: string): Promise<TurnResult> {
	const now = Date.now();
	if (isolateTurnCache && isolateTurnCache.expiresAt > now + 3_600_000) {
		return {
			iceServers: isolateTurnCache.iceServers,
			turnEnabled: true,
			ttl: Math.floor((isolateTurnCache.expiresAt - now) / 1000),
			cached: true,
		};
	}

	const keyId = env.TURN_KEY_ID;
	const apiToken = env.TURN_KEY_API_TOKEN;
	if (!keyId || !apiToken) {
		return {
			iceServers: FALLBACK_ICE_SERVERS,
			turnEnabled: false,
			ttl: 3600,
			cached: false,
		};
	}

	// Route TURN credential minting + 12-hour SQLite cache to a US-West DO
	// so edge PoPs with slow/stalled routes to rtc.live.cloudflare.com never hang.
	const stubId = env.STUDIO_ROOM.idFromName("__global_turn_cache__");
	const stub = env.STUDIO_ROOM.get(stubId, { locationHint: "wnam" });

	const fallbackResult: TurnResult = {
		iceServers: FALLBACK_ICE_SERVERS,
		turnEnabled: false,
		ttl: 3600,
		cached: false,
	};

	const fallbackTimeout = new Promise<TurnResult>((resolve) => {
		setTimeout(() => {
			resolve(fallbackResult);
		}, 4500);
	});

	const fetchFromDo = async (): Promise<TurnResult> => {
		try {
			const res = await stub.fetch(
				`https://turn.internal/turn-cache?hint=${encodeURIComponent(roomHash)}`,
			);
			if (!res.ok) {
				return fallbackResult;
			}
			return await res.json<TurnResult>();
		} catch {
			return fallbackResult;
		}
	};

	const result = await Promise.race([fetchFromDo(), fallbackTimeout]);

	if (result.turnEnabled && result.iceServers.length > 0) {
		isolateTurnCache = {
			iceServers: result.iceServers,
			expiresAt: Date.now() + result.ttl * 1000,
		};
	}

	return result;
}

async function handleIceServers(request: Request): Promise<Response> {
	const startedAt = Date.now();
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

	const result = await fetchTurnWithHardTimeout(roomHash);
	console.log(
		JSON.stringify({
			event: "ice_servers_served",
			turnEnabled: result.turnEnabled,
			cached: result.cached,
			durationMs: Date.now() - startedAt,
		}),
	);

	return new Response(
		JSON.stringify({
			iceServers: result.iceServers,
			turnEnabled: result.turnEnabled,
			ttl: result.ttl,
		}),
		{ status: 200, headers },
	);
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
				version: "1.0.1",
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
