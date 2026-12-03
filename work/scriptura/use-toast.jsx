// Lightweight global toasts — single source of truth, no Radix runtime.
// Behavior (user-facing contract):
//   - every toast auto-removes: visible 2.3s, 200ms exit animation
//   - toast({ id }) with the same id REPLACES the running toast and restarts
//     its timer (no stacking when "Sound saved" fires repeatedly)
//   - swiping a toast to the left dismisses it immediately (toaster.jsx)
import { useState, useEffect } from "react";

const VISIBLE_MS = 2300;
const EXIT_MS = 200;
const TOAST_LIMIT = 3;

const actionTypes = {
  ADD_TOAST: "ADD_TOAST",
  UPDATE_TOAST: "UPDATE_TOAST",
  DISMISS_TOAST: "DISMISS_TOAST",
  REMOVE_TOAST: "REMOVE_TOAST",
};

let count = 0;

function genId() {
  count = (count + 1) % Number.MAX_VALUE;
  return count.toString();
}

const toastTimeouts = new Map();

function clearTimers(toastId) {
  const timers = toastTimeouts.get(toastId);
  if (timers) {
    timers.forEach((t) => clearTimeout(t));
    toastTimeouts.delete(toastId);
  }
}

// close (plays the exit animation) then remove from the store
function scheduleRemoval(toastId, visibleMs = VISIBLE_MS) {
  clearTimers(toastId);
  const timers = [
    setTimeout(() => {
      dispatch({ type: actionTypes.DISMISS_TOAST, toastId });
    }, visibleMs),
    setTimeout(() => {
      toastTimeouts.delete(toastId);
      dispatch({ type: actionTypes.REMOVE_TOAST, toastId });
    }, visibleMs + EXIT_MS),
  ];
  toastTimeouts.set(toastId, timers);
}

export const reducer = (state, action) => {
  switch (action.type) {
    case actionTypes.ADD_TOAST:
      return {
        ...state,
        toasts: [action.toast, ...state.toasts].slice(0, TOAST_LIMIT),
      };
    case actionTypes.UPDATE_TOAST:
      return {
        ...state,
        toasts: state.toasts.map((t) =>
          t.id === action.toast.id ? { ...t, ...action.toast, open: true } : t
        ),
      };
    case actionTypes.DISMISS_TOAST: {
      const { toastId } = action;
      return {
        ...state,
        toasts: state.toasts.map((t) =>
          t.id === toastId || toastId === undefined ? { ...t, open: false } : t
        ),
      };
    }
    case actionTypes.REMOVE_TOAST:
      if (action.toastId === undefined) return { ...state, toasts: [] };
      return {
        ...state,
        toasts: state.toasts.filter((t) => t.id !== action.toastId),
      };
  }
};

const listeners = [];

let memoryState = { toasts: [] };

function dispatch(action) {
  memoryState = reducer(memoryState, action);
  listeners.forEach((listener) => listener(memoryState));
}

function toast({ ...props }) {
  const id = props.id || genId();
  const exists = memoryState.toasts.some((t) => t.id === id);

  if (exists) {
    // replace + restart the timer instead of stacking a duplicate
    dispatch({ type: actionTypes.UPDATE_TOAST, toast: { ...props, id, open: true } });
    scheduleRemoval(id);
  } else {
    dispatch({
      type: actionTypes.ADD_TOAST,
      toast: { ...props, id, open: true },
    });
    scheduleRemoval(id);
  }

  return {
    id,
    dismiss: () => {
      clearTimers(id);
      dispatch({ type: actionTypes.DISMISS_TOAST, toastId: id });
      setTimeout(() => dispatch({ type: actionTypes.REMOVE_TOAST, toastId: id }), EXIT_MS);
    },
    update: (p) => dispatch({ type: actionTypes.UPDATE_TOAST, toast: { ...p, id, open: true } }),
  };
}

function useToast() {
  const [state, setState] = useState(memoryState);

  useEffect(() => {
    listeners.push(setState);
    return () => {
      const index = listeners.indexOf(setState);
      if (index > -1) listeners.splice(index, 1);
    };
  }, [state]);

  return {
    ...state,
    toast,
    dismiss: (toastId) => {
      if (toastId) {
        clearTimers(toastId);
        dispatch({ type: actionTypes.DISMISS_TOAST, toastId });
        setTimeout(() => dispatch({ type: actionTypes.REMOVE_TOAST, toastId }), EXIT_MS);
      } else {
        memoryState.toasts.forEach((t) => clearTimers(t.id));
        dispatch({ type: actionTypes.DISMISS_TOAST });
        setTimeout(() => dispatch({ type: actionTypes.REMOVE_TOAST }), EXIT_MS);
      }
    },
  };
}

export { useToast, toast };
