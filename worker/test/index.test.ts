import { exports } from "cloudflare:workers";
import { describe, expect, it } from "vite-plus/test";

interface HealthBody {
	ok: boolean;
	service: string;
}

interface IceBody {
	iceServers: Array<{ urls: Array<string> }>;
}

interface RoomMessage {
	type: string;
	polite?: boolean;
	from?: string;
}

function parseRoomMessage(raw: string): RoomMessage | null {
	const parsed: unknown = JSON.parse(raw);
	if (
		typeof parsed !== "object" ||
		parsed === null ||
		!("type" in parsed) ||
		typeof parsed.type !== "string"
	) {
		return null;
	}
	return {
		type: parsed.type,
		polite: "polite" in parsed && typeof parsed.polite === "boolean" ? parsed.polite : undefined,
		from: "from" in parsed && typeof parsed.from === "string" ? parsed.from : undefined,
	};
}

describe("PureChord signaling Worker", () => {
	it("serves health check", async () => {
		const response = await exports.default.fetch("https://example.com/health");
		expect(response.status).toBe(200);
		const body = await response.json<HealthBody>();
		expect(body.ok).toBe(true);
		expect(body.service).toBe("purechord");
	});

	it("serves the Web Companion page", async () => {
		const response = await exports.default.fetch("https://example.com/");
		expect(response.status).toBe(200);
		const html = await response.text();
		expect(html).toContain("PureChord");
		expect(html).toContain("510000");
	});

	it("validates room identifier on /api/ice-servers and returns fallback STUN when TURN secrets are absent", async () => {
		const bad = await exports.default.fetch("https://example.com/api/ice-servers", {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify({ roomHash: "ab" }),
		});
		expect(bad.status).toBe(400);

		const ok = await exports.default.fetch("https://example.com/api/ice-servers", {
			method: "POST",
			headers: { "Content-Type": "application/json" },
			body: JSON.stringify({ roomHash: "abcd1234efgh5678" }),
		});
		expect(ok.status).toBe(200);
		const data = await ok.json<IceBody>();
		expect(data.iceServers.length).toBeGreaterThan(0);
	});

	it("coordinates 2 peers in StudioRoom and rejects a 3rd peer", async () => {
		const roomUrl = "https://example.com/ws/room/test_studio_room_01?peerId=peerA&name=Guitar";
		const resA = await exports.default.fetch(roomUrl, {
			headers: { Upgrade: "websocket" },
		});
		expect(resA.status).toBe(101);
		const wsA = resA.webSocket;
		expect(wsA).toBeTruthy();
		if (!wsA) {
			return;
		}
		wsA.accept();

		const msgsA: Array<RoomMessage> = [];
		wsA.addEventListener("message", (ev) => {
			if (typeof ev.data === "string" && ev.data !== "pong") {
				const m = parseRoomMessage(ev.data);
				if (m) {
					msgsA.push(m);
				}
			}
		});

		const resB = await exports.default.fetch(
			"https://example.com/ws/room/test_studio_room_01?peerId=peerB&name=Listener",
			{ headers: { Upgrade: "websocket" } },
		);
		expect(resB.status).toBe(101);
		const wsB = resB.webSocket;
		expect(wsB).toBeTruthy();
		if (!wsB) {
			return;
		}
		wsB.accept();

		const msgsB: Array<RoomMessage> = [];
		wsB.addEventListener("message", (ev) => {
			if (typeof ev.data === "string" && ev.data !== "pong") {
				const m = parseRoomMessage(ev.data);
				if (m) {
					msgsB.push(m);
				}
			}
		});

		wsA.send(
			JSON.stringify({
				type: "signal",
				payload: {
					kind: "description",
					description: { type: "offer", sdp: "v=0" },
				},
			}),
		);

		const resC = await exports.default.fetch(
			"https://example.com/ws/room/test_studio_room_01?peerId=peerC&name=Intruder",
			{ headers: { Upgrade: "websocket" } },
		);
		const wsC = resC.webSocket;
		const msgsC: Array<RoomMessage> = [];
		if (wsC) {
			wsC.accept();
			wsC.addEventListener("message", (ev) => {
				if (typeof ev.data === "string") {
					const m = parseRoomMessage(ev.data);
					if (m) {
						msgsC.push(m);
					}
				}
			});
		}

		await new Promise<void>((resolve) => {
			setTimeout(resolve, 150);
		});

		expect(msgsA.some((m) => m.type === "welcome" && m.polite === false)).toBe(true);
		expect(msgsA.some((m) => m.type === "peer-joined")).toBe(true);
		expect(msgsB.some((m) => m.type === "welcome" && m.polite === true)).toBe(true);
		expect(msgsB.some((m) => m.type === "signal" && m.from === "peerA")).toBe(true);
		expect(msgsC.some((m) => m.type === "room-full")).toBe(true);

		wsA.close(1000, "done");
		wsB.close(1000, "done");
	});
});
