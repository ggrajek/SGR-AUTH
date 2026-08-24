import { getStore } from '@netlify/blobs';
import { randomUUID } from 'node:crypto';

async function getFirebaseAccessToken() {
  const header = {
    alg: "RS256",
    typ: "JWT"
  };

  const now = Math.floor(Date.now() / 1000);

  const payload = {
    iss: process.env.FIREBASE_CLIENT_EMAIL,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    exp: now + 3600,
    iat: now
  };

  function base64url(obj) {
    return Buffer.from(JSON.stringify(obj))
      .toString("base64")
      .replace(/=/g, "")
      .replace(/\+/g, "-")
      .replace(/\//g, "_");
  }

  const unsigned = `${base64url(header)}.${base64url(payload)}`;

  const privateKey = process.env.FIREBASE_PRIVATE_KEY.replace(/\\n/g, "\n");

  const crypto = await import("node:crypto");

  const signer = crypto.createSign("RSA-SHA256");
  signer.update(unsigned);

  const signature = signer
    .sign(privateKey, "base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");

  const jwt = `${unsigned}.${signature}`;

  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: {
      "content-type": "application/x-www-form-urlencoded"
    },
    body:
      "grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer" +
      "&assertion=" +
      encodeURIComponent(jwt)
  });

  const data = await response.json();

  return data.access_token;
}


async function sendPush(challengeId) {

  const token = await getFirebaseAccessToken();

  const response = await fetch(
    `https://fcm.googleapis.com/v1/projects/${process.env.FIREBASE_PROJECT_ID}/messages:send`,
    {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${token}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        message: {
          token: process.env.FIREBASE_DEVICE_TOKEN,
          data: {
            challengeId: challengeId
          }
        }
      })
    }
  );

  if (!response.ok) {
    console.log("FCM ERROR", await response.text());
  }
}


export default async (req) => {

  if (req.method !== 'POST') {
    return new Response('Method not allowed', { status: 405 });
  }

  const body = await req.json().catch(() => ({}));

  const id = randomUUID()
    .split('-')[0]
    .toUpperCase();

  const record = {
    id,
    application: body.application || 'GitHub',
    status: 'pending',
    createdAt: new Date().toISOString()
  };


  const store = getStore({
    name: 'sgr-auth-challenges',
    consistency: 'strong'
  });

  await store.setJSON(id, record);


  // NEW: Send push notification
  await sendPush(id);


  return Response.json(record, {
    headers: {
      'cache-control': 'no-store'
    }
  });
};