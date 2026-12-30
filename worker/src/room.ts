import { DurableObject } from "cloudflare:workers";

interface PeerAttachment {
	peerId: string;
	name: string;
	polite: boolean;
	joinedAt: number;
}

type SignalPayload =
	| {
			kind: "description";
			description: { type: string; sdp: string };
	  }
	| {
			kind: "candidate";
			candidate: {
				candidate: string;
				sdpMid?: string | null;
				sdpMLineIndex?: number | null;
			};
	  }
	| {
			kind: "media-state";
			micMuted?: boolean;
			videoEnabled?: boolean;
			audioPreset?: string;
			bitrateKbps?: number;
	  };

type OutboundEvent =
	| {
			type: "welcome";
			peerId: string;
			name: string;
			polite: boolean;
			roomOccupancy: number;
			peerPresent: boolean;
			remotePeerId: string | null;
			remoteName: string | null;
	  }
	| {
			type: "peer-joined";
			peerId: string;
			name: string;
			roomOccupancy: number;
			shouldInitiate: boolean;
	  }
	| {
			type: "peer-left";
			peerId: string;
			name: string;
			roomOccupancy: number;
	  }
	| {
			type: "signal";
			from: string;
			name: string;
			payload: SignalPayload;
	  }
	| {
			type: "room-full";
			message: string;
	  }
	| {
			type: "error";
			message: string;
	  };

const MAX_PEERS_PER_ROOM = 2;
const MAX_SIGNAL_BYTES = 128 * 1024;

function isObject(value: unknown): value is object {
	return typeof value === "object" && value !== null && !Array.isArray(value);
}

function parseAttachment(raw: unknown): PeerAttachment | null {
	if (
		!isObject(raw) ||
		!("peerId" in raw) ||
		!("name" in raw) ||
		!("polite" in raw) ||
		!("joinedAt" in raw)
	) {
		return null;
	}
	if (
		typeof raw.peerId !== "string" ||
		typeof raw.name !== "string" ||
		typeof raw.polite !== "boolean" ||
		typeof raw.joinedAt !== "number"
	) {
		return null;
	}
	return {
		peerId: raw.peerId,
		name: raw.name,
		polite: raw.polite,
		joinedAt: raw.joinedAt,
	};
}

function parseSignalPayload(raw: unknown): SignalPayload | null {
	if (!isObject(raw) || !("kind" in raw) || typeof raw.kind !== "string") {
		return null;
	}
	if (raw.kind === "description" && "description" in raw) {
		const desc = raw.description;
		if (
			isObject(desc) &&
			"type" in desc &&
			"sdp" in desc &&
			typeof desc.type === "string" &&
			typeof desc.sdp === "string"
		) {
			return {
				kind: "description",
				description: { type: desc.type, sdp: desc.sdp },
			};
		}
		return null;
	}
	if (raw.kind === "candidate" && "candidate" in raw) {
		const cand = raw.candidate;
		if (isObject(cand) && "candidate" in cand && typeof cand.candidate === "string") {
			const sdpMid = "sdpMid" in cand && typeof cand.sdpMid === "string" ? cand.sdpMid : null;
			const sdpMLineIndex =
				"sdpMLineIndex" in cand && typeof cand.sdpMLineIndex === "number"
					? cand.sdpMLineIndex
					: null;
			return {
				kind: "candidate",
				candidate: {
					candidate: cand.candidate,
					sdpMid,
					sdpMLineIndex,
				},
			};
		}
		return null;
	}
	if (raw.kind === "media-state") {
		return {
			kind: "media-state",
			micMuted: "micMuted" in raw && typeof raw.micMuted === "boolean" ? raw.micMuted : undefined,
			videoEnabled:
				"videoEnabled" in raw && typeof raw.videoEnabled === "boolean"
					? raw.videoEnabled
					: undefined,
			audioPreset:
				"audioPreset" in raw && typeof raw.audioPreset === "string" ? raw.audioPreset : undefined,
			bitrateKbps:
				"bitrateKbps" in raw && typeof raw.bitrateKbps === "number" ? raw.bitrateKbps : undefined,
		};
	}
	return null;
}

export interface IceServerEntry {
	urls: string | Array<string>;
	username?: string;
	credential?: string;
}

export interface TurnResult {
	iceServers: Array<IceServerEntry>;
	turnEnabled: boolean;
	ttl: number;
	cached: boolean;
}

interface TurnApiResponse {
	iceServers: Array<IceServerEntry>;
}

const FALLBACK_STUN_SERVERS: Array<IceServerEntry> = [
	{
		urls: [
			"stun:stun.cloudflare.com:3478",
			"stun:stun.cloudflare.com:443",
			"stun:stun.l.google.com:19302",
		],
	},
];

function parseIceServersJson(raw: string): Array<IceServerEntry> | null {
	try {
		const parsed: unknown = JSON.parse(raw);
		if (!Array.isArray(parsed)) {
			return null;
		}
		const entries: Array<IceServerEntry> = [];
		for (const item of parsed) {
			if (!isObject(item) || !("urls" in item)) {
				continue;
			}
			const urls = item.urls;
			let validUrls: string | Array<string> | null = null;
			if (typeof urls === "string") {
				validUrls = urls;
			} else if (Array.isArray(urls) && urls.every((u): u is string => typeof u === "string")) {
				validUrls = urls;
			}
			if (!validUrls) {
				continue;
			}
			entries.push({
				urls: validUrls,
				username:
					"username" in item && typeof item.username === "string" ? item.username : undefined,
				credential:
					"credential" in item && typeof item.credential === "string" ? item.credential : undefined,
			});
		}
		return entries;
	} catch {
		return null;
	}
}

export class StudioRoom extends DurableObject<Cloudflare.Env> {
	constructor(ctx: DurableObjectState, env: Cloudflare.Env) {
		super(ctx, env);
		// Answer keepalive pings at the edge without waking the Durable Object.
		this.ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
	}

	async getTurnIceServers(roomHint: string): Promise<TurnResult> {
		const keyId = this.env.TURN_KEY_ID;
		const apiToken = this.env.TURN_KEY_API_TOKEN;
		if (!keyId || !apiToken) {
			return {
				iceServers: FALLBACK_STUN_SERVERS,
				turnEnabled: false,
				ttl: 3600,
				cached: false,
			};
		}

		this.ctx.storage.sql.exec(`
			CREATE TABLE IF NOT EXISTS turn_cache (
				id INTEGER PRIMARY KEY CHECK (id = 1),
				payload TEXT NOT NULL,
				expires_at INTEGER NOT NULL
			)
		`);

		const now = Date.now();
		const rows = this.ctx.storage.sql
			.exec<{ payload: string; expires_at: number }>(
				"SELECT payload, expires_at FROM turn_cache WHERE id = 1",
			)
			.toArray();
		const cached = rows[0];
		if (cached && cached.expires_at > now + 3_600_000) {
			const parsed = parseIceServersJson(cached.payload);
			if (parsed && parsed.length > 0) {
				return {
					iceServers: parsed,
					turnEnabled: true,
					ttl: Math.floor((cached.expires_at - now) / 1000),
					cached: true,
				};
			}
		}

		try {
			const res = await fetch(
				`https://rtc.live.cloudflare.com/v1/turn/keys/${keyId}/credentials/generate-ice-servers`,
				{
					method: "POST",
					headers: {
						Authorization: `Bearer ${apiToken}`,
						"Content-Type": "application/json",
					},
					body: JSON.stringify({
						ttl: 86_400,
						customIdentifier: `room_${roomHint.slice(0, 16)}`,
					}),
					signal: AbortSignal.timeout(3500),
				},
			);

			if (!res.ok) {
				console.warn(JSON.stringify({ event: "do_turn_error", status: res.status }));
				return {
					iceServers: FALLBACK_STUN_SERVERS,
					turnEnabled: false,
					ttl: 3600,
					cached: false,
				};
			}

			const data = await res.json<TurnApiResponse>();
			const expiresAt = now + 43_200_000;
			this.ctx.storage.sql.exec(
				"INSERT OR REPLACE INTO turn_cache (id, payload, expires_at) VALUES (1, ?, ?)",
				JSON.stringify(data.iceServers),
				expiresAt,
			);

			return {
				iceServers: data.iceServers,
				turnEnabled: true,
				ttl: 43_200,
				cached: false,
			};
		} catch (error) {
			console.error(
				JSON.stringify({
					event: "do_turn_timeout_or_error",
					message: error instanceof Error ? error.message : String(error),
				}),
			);
			return {
				iceServers: FALLBACK_STUN_SERVERS,
				turnEnabled: false,
				ttl: 3600,
				cached: false,
			};
		}
	}

	async fetch(request: Request): Promise<Response> {
		const url = new URL(request.url);
		if (url.pathname === "/turn-cache") {
			const hint = url.searchParams.get("hint") ?? "default";
			const result = await this.getTurnIceServers(hint);
			return Response.json(result);
		}

		if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
			return Response.json({ error: "Expected WebSocket upgrade" }, { status: 426 });
		}
		const requestedPeerId = (url.searchParams.get("peerId") ?? "")
			.replaceAll(/[^a-zA-Z0-9_-]/g, "")
			.slice(0, 48);
		const peerId = requestedPeerId || crypto.randomUUID();
		const rawName = (url.searchParams.get("name") ?? "Musician").trim();
		const name = (rawName || "Musician").slice(0, 32);

		const existingSockets = this.ctx.getWebSockets();

		// Evict stale socket if the same peerId is reconnecting after a network drop.
		const activePeers: Array<{ ws: WebSocket; meta: PeerAttachment }> = [];
		for (const ws of existingSockets) {
			const meta = this.readAttachment(ws);
			if (!meta) {
				try {
					ws.close(1001, "Stale session");
				} catch {
					// ignore already closed socket
				}
				continue;
			}
			if (meta.peerId === peerId) {
				try {
					ws.close(1000, "Replaced by reconnection");
				} catch {
					// ignore already closed socket
				}
				continue;
			}
			activePeers.push({ ws, meta });
		}

		const pair = new WebSocketPair();
		const [client, server] = Object.values(pair);

		if (activePeers.length >= MAX_PEERS_PER_ROOM) {
			server.accept();
			this.safeSend(server, {
				type: "room-full",
				message: "This private studio already has 2 people connected.",
			});
			server.close(4003, "Room full");
			return new Response(null, { status: 101, webSocket: client });
		}

		// Guarantee opposite WebRTC Perfect Negotiation roles for the two peers.
		const existingPeer = activePeers[0];
		const polite = existingPeer ? !existingPeer.meta.polite : false;

		const attachment: PeerAttachment = {
			peerId,
			name,
			polite,
			joinedAt: Date.now(),
		};

		this.ctx.acceptWebSocket(server, [peerId]);
		server.serializeAttachment(attachment);

		const roomOccupancy = activePeers.length + 1;
		this.safeSend(server, {
			type: "welcome",
			peerId,
			name,
			polite,
			roomOccupancy,
			peerPresent: Boolean(existingPeer),
			remotePeerId: existingPeer?.meta.peerId ?? null,
			remoteName: existingPeer?.meta.name ?? null,
		});

		if (existingPeer) {
			this.safeSend(existingPeer.ws, {
				type: "peer-joined",
				peerId,
				name,
				roomOccupancy,
				shouldInitiate: !existingPeer.meta.polite,
			});
			if (!polite) {
				this.safeSend(server, {
					type: "peer-joined",
					peerId: existingPeer.meta.peerId,
					name: existingPeer.meta.name,
					roomOccupancy,
					shouldInitiate: true,
				});
			}
		}

		console.log(
			JSON.stringify({
				event: "peer_connected",
				roomOccupancy,
				polite,
			}),
		);

		return new Response(null, { status: 101, webSocket: client });
	}

	async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
		if (typeof message !== "string") {
			this.safeSend(ws, {
				type: "error",
				message: "Binary signaling messages are not supported.",
			});
			return;
		}

		if (message.length > MAX_SIGNAL_BYTES) {
			this.safeSend(ws, {
				type: "error",
				message: "Signaling payload too large.",
			});
			return;
		}

		let parsed: unknown;
		try {
			parsed = JSON.parse(message);
		} catch {
			this.safeSend(ws, {
				type: "error",
				message: "Invalid JSON signaling payload.",
			});
			return;
		}

		const sender = this.readAttachment(ws);
		if (!sender) {
			ws.close(1008, "Missing session state");
			return;
		}

		if (
			!isObject(parsed) ||
			!("type" in parsed) ||
			parsed.type !== "signal" ||
			!("payload" in parsed)
		) {
			return;
		}

		const payload = parseSignalPayload(parsed.payload);
		if (!payload) {
			this.safeSend(ws, {
				type: "error",
				message: "Unsupported signaling payload.",
			});
			return;
		}

		const outbound: OutboundEvent = {
			type: "signal",
			from: sender.peerId,
			name: sender.name,
			payload,
		};

		for (const peerWs of this.ctx.getWebSockets()) {
			if (peerWs === ws) {
				continue;
			}
			this.safeSend(peerWs, outbound);
		}
	}

	async webSocketClose(ws: WebSocket, code: number, reason: string): Promise<void> {
		this.notifyPeerLeft(ws);
		if (code !== 1005 && code !== 1006) {
			try {
				ws.close(code, reason);
			} catch {
				// already closed
			}
		}
	}

	async webSocketError(ws: WebSocket): Promise<void> {
		this.notifyPeerLeft(ws);
	}

	private notifyPeerLeft(ws: WebSocket): void {
		const leaving = this.readAttachment(ws);
		if (!leaving) {
			return;
		}

		const remaining = this.ctx.getWebSockets().filter((socket) => socket !== ws);

		for (const peerWs of remaining) {
			this.safeSend(peerWs, {
				type: "peer-left",
				peerId: leaving.peerId,
				name: leaving.name,
				roomOccupancy: remaining.length,
			});
		}

		console.log(
			JSON.stringify({
				event: "peer_disconnected",
				remainingPeers: remaining.length,
			}),
		);
	}

	private readAttachment(ws: WebSocket): PeerAttachment | null {
		try {
			return parseAttachment(ws.deserializeAttachment());
		} catch {
			return null;
		}
	}

	private safeSend(ws: WebSocket, data: OutboundEvent): void {
		try {
			ws.send(JSON.stringify(data));
		} catch {
			// ignore disconnected socket
		}
	}
}
