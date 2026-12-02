const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

import { createClientFromRequest } from 'npm:@base44/sdk@0.8.54';
import { secrets } from 'base44:runtime';

const MESIBO_APP_ID = 'com.scriptura.app';
const MESIBO_BACKEND_URL = 'https://api.mesibo.com/backend';

export default async function(req) {
  try {
    const base44 = createClientFromRequest(req);
    const user = await db.auth.me().catch((e) => (e.status === 401 ? null : Promise.reject(e)));
    if (!user) return Response.json({ error: 'Unauthorized' }, { status: 401 });

    const appToken = secrets.get('MESIBO_APP_TOKEN');
    if (!appToken) {
      return Response.json({ error: 'MESIBO_APP_TOKEN secret not configured. Sign up at mesibo.com, create an app, and set the App Token.' }, { status: 500 });
    }

    // Use user email as the mesibo address (unique identifier)
    const address = user.email || user.id;
    if (!address) {
      return Response.json({ error: 'User has no email or ID to use as mesibo address' }, { status: 400 });
    }

    // Call mesibo backend API to create/get a user access token
    const payload = {
      op: 'useradd',
      token: appToken,
      user: {
        address: address,
        token: {
          appid: MESIBO_APP_ID,
          expiry: 525600 // 1 year in minutes
        }
      }
    };

    const res = await fetch(MESIBO_BACKEND_URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(15000)
    });

    const data = await res.json();

    if (!data.result || !data.user || !data.user.token) {
      return Response.json({
        error: 'Mesibo user creation failed',
        details: data
      }, { status: 500 });
    }

    return Response.json({
      token: data.user.token,
      uid: data.user.uid,
      address: address,
      appId: MESIBO_APP_ID,
      userName: user.full_name || address
    });
  } catch (error) {
    return Response.json({ error: error.message }, { status: 500 });
  }
}