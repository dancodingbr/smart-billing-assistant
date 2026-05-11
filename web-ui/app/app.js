/**
 * Smart Billing Assistant — Chat UI
 *
 * Session flow:
 *   1. Customer enters their ID → POST /auth/demo-token → JWT stored in memory
 *   2. POST /chat/session       → session_id stored in memory
 *   3. Per message: POST /chat  → render assistant reply
 */

const AGENT_URL = "http://localhost:8000";

// In-memory state (never persisted to localStorage / sessionStorage)
let accessToken = null;
let sessionId = null;

// ── DOM refs ──────────────────────────────────────────────────────────────────

const loginScreen = document.getElementById("login-screen");
const chatScreen = document.getElementById("chat-screen");
const customerIdInput = document.getElementById("customer-id-input");
const startBtn = document.getElementById("start-btn");
const loginError = document.getElementById("login-error");
const messageThread = document.getElementById("message-thread");
const msgInput = document.getElementById("msg-input");
const sendBtn = document.getElementById("send-btn");

// ── Session init ──────────────────────────────────────────────────────────────

startBtn.addEventListener("click", startSession);
customerIdInput.addEventListener("keydown", (e) => {
  if (e.key === "Enter") startSession();
});

async function startSession() {
  const customerId = customerIdInput.value.trim();
  if (!customerId) {
    loginError.textContent = "Please enter a customer ID.";
    return;
  }
  loginError.textContent = "";
  startBtn.disabled = true;
  startBtn.textContent = "Connecting…";

  try {
    // Step 1 — obtain demo JWT
    const tokenResp = await fetch(`${AGENT_URL}/auth/demo-token`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ customer_id: customerId }),
    });
    if (!tokenResp.ok) {
      const body = await tokenResp.json().catch(() => ({}));
      throw new Error(body.detail || `Token request failed (${tokenResp.status})`);
    }
    accessToken = (await tokenResp.json()).access_token;

    // Step 2 — create session
    const sessionResp = await fetch(`${AGENT_URL}/chat/session`, {
      method: "POST",
      headers: authHeaders(),
    });
    if (!sessionResp.ok) throw new Error(`Session creation failed (${sessionResp.status})`);
    sessionId = (await sessionResp.json()).session_id;

    // Show chat
    loginScreen.style.display = "none";
    chatScreen.style.display = "flex";
    appendBubble("assistant", "Hello! I'm your billing assistant. How can I help you today?");
    msgInput.focus();
  } catch (err) {
    loginError.textContent = err.message;
  } finally {
    startBtn.disabled = false;
    startBtn.textContent = "Start Chat";
  }
}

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
