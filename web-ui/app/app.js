/**
 * Smart Billing Assistant — Chat UI
 *
 * Session flow (automatic, no user input required):
 *   1. Page load → POST /auth/demo-token with hardcoded demo customer → JWT stored in memory
 *   2. POST /chat/session → session_id stored in memory
 *   3. Per message: POST /chat → render assistant reply
 */

const AGENT_URL = "http://localhost:8000";
const DEMO_CUSTOMER_ID = "00000000-0000-0000-0000-000000000001";

let accessToken = null;
let sessionId = null;

// ── DOM refs ──────────────────────────────────────────────────────────────────

const messageThread = document.getElementById("message-thread");
const msgInput = document.getElementById("msg-input");
const sendBtn = document.getElementById("send-btn");

// ── Auto-init on page load ────────────────────────────────────────────────────

const connectingBubble = appendBubble("assistant", "Connecting…", "typing");

async function initSession() {
  try {
    const tokenResp = await fetch(`${AGENT_URL}/auth/demo-token`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ customer_id: DEMO_CUSTOMER_ID }),
    });
    if (!tokenResp.ok) throw new Error(`Token request failed (${tokenResp.status})`);
    accessToken = (await tokenResp.json()).access_token;

    const sessionResp = await fetch(`${AGENT_URL}/chat/session`, {
      method: "POST",
      headers: authHeaders(),
    });
    if (!sessionResp.ok) throw new Error(`Session creation failed (${sessionResp.status})`);
    sessionId = (await sessionResp.json()).session_id;

    connectingBubble.remove();
    appendBubble("assistant", "Hello! I'm your billing assistant. How can I help you today?");
    setSending(false);
    msgInput.focus();
  } catch (err) {
    connectingBubble.classList.remove("typing");
    connectingBubble.textContent = `Failed to connect: ${err.message}`;
  }
}

initSession();

// ── Sending messages ──────────────────────────────────────────────────────────

sendBtn.addEventListener("click", sendMessage);
msgInput.addEventListener("keydown", (e) => {
  if (e.key === "Enter" && !e.shiftKey) {
    e.preventDefault();
    sendMessage();
  }
});

async function sendMessage() {
  const text = msgInput.value.trim();
  if (!text || sendBtn.disabled) return;

  msgInput.value = "";
  autoResize();
  appendBubble("user", text);
  setSending(true);

  const typingBubble = appendBubble("assistant", "Typing…", "typing");

  try {
    const resp = await fetch(`${AGENT_URL}/chat`, {
      method: "POST",
      headers: { ...authHeaders(), "Content-Type": "application/json" },
      body: JSON.stringify({ session_id: sessionId, message: text }),
    });
    if (!resp.ok) throw new Error(`Request failed (${resp.status})`);
    const { response } = await resp.json();
    typingBubble.remove();
    appendBubble("assistant", response);
  } catch (err) {
    typingBubble.classList.remove("typing");
    typingBubble.textContent = `Error: ${err.message}`;
  } finally {
    setSending(false);
    scrollToBottom();
  }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

function authHeaders() {
  return { Authorization: `Bearer ${accessToken}` };
}

function appendBubble(role, text, extraClass = "") {
  const bubble = document.createElement("div");
  bubble.className = `bubble ${role}${extraClass ? " " + extraClass : ""}`;
  bubble.textContent = text;
  messageThread.appendChild(bubble);
  scrollToBottom();
  return bubble;
}

function scrollToBottom() {
  messageThread.scrollTop = messageThread.scrollHeight;
}

function setSending(busy) {
  sendBtn.disabled = busy;
  msgInput.disabled = busy;
}

function autoResize() {
  msgInput.style.height = "auto";
  msgInput.style.height = msgInput.scrollHeight + "px";
}

msgInput.addEventListener("input", autoResize);
