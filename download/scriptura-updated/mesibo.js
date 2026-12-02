// Mesibo SDK loader and helper utilities

let loadPromise = null;

export const MESIBO_APP_ID = 'com.scriptura.app';

export function loadMesiboSDK() {
  if (typeof window !== 'undefined' && window.Mesibo) {
    return Promise.resolve(window.Mesibo);
  }
  if (loadPromise) return loadPromise;

  loadPromise = new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = 'https://cdn.mesibo.com/api/mesibo.js';
    script.async = true;
    script.onload = () => {
      if (window.Mesibo) {
        resolve(window.Mesibo);
      } else {
        reject(new Error('Mesibo SDK loaded but Mesibo constructor not found'));
      }
    };
    script.onerror = () => {
      loadPromise = null;
      reject(new Error('Failed to load Mesibo SDK from CDN'));
    };
    document.head.appendChild(script);
  });

  return loadPromise;
}

// Create and initialize a Mesibo instance with a listener
export function createMesiboInstance(token, listener) {
  const api = new window.Mesibo();
  api.setAppName(MESIBO_APP_ID);
  api.setAccessToken(token);
  api.setListener(listener);
  api.setDatabase('mesibo_scriptura');
  api.start();
  return api;
}

// Get or create a user profile for a given address
export function getProfile(api, address, type) {
  // type: 0 = one-on-one, 1 = group
  return api.getProfile(address, type || 0);
}

// Send a text message
export function sendTextMessage(api, address, text) {
  const profile = api.getProfile(address, 0);
  const msg = profile.newMessage();
  msg.message = text;
  msg.send();
  return msg;
}

// Send a file (image, video, audio, document)
export function sendFileMessage(api, address, file, title) {
  const profile = api.getProfile(address, 0);
  const msg = profile.newMessage();
  if (title) msg.title = title;
  msg.setContent(file);
  msg.send();
  return msg;
}

// Create a listener object from callback functions
export function createListener(callbacks) {
  const listener = {};
  if (callbacks.onMessage) listener.Mesibo_onMessage = callbacks.onMessage;
  if (callbacks.onMessageStatus) listener.Mesibo_onMessageStatus = callbacks.onMessageStatus;
  if (callbacks.onMessageUpdate) listener.Mesibo_onMessageUpdate = callbacks.onMessageUpdate;
  if (callbacks.onConnection) listener.Mesibo_onConnection = callbacks.onConnection;
  if (callbacks.onPresence) listener.Mesibo_onPresence = callbacks.onPresence;
  return listener;
}

// Call status constants (from mesibo SDK)
export const MESIBO_CALL_STATUS_NONE = 0;
export const MESIBO_CALL_STATUS_RINGING = 1;
export const MESIBO_CALL_STATUS_ANSWER = 2;
export const MESIBO_CALL_STATUS_CONNECTING = 3;
export const MESIBO_CALL_STATUS_CONNECTED = 4;
export const MESIBO_CALL_STATUS_COMPLETE = 5;
export const MESIBO_CALL_STATUS_BUSY = 6;
export const MESIBO_CALL_STATUS_FAIL = 7;
export const MESIBO_CALL_STATUS_HANGUP = 8;
export const MESIBO_CALL_STATUS_REJECT = 9;
export const MESIBO_CALL_STATUS_NOANSWER = 10;

// Connection status constants
export const MESIBO_OK = 1;
export const MESIBO_STOP = 2;
export const MESIBO_CONNECTING = 4;
export const MESIBO_CONNECTED = 5;
export const MESIBO_DISCONNECTED = 6;
export const MESIBO_AUTHERROR = 7;