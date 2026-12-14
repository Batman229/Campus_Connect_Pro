/*
 * store.js - a tiny Redux-style state container (vanilla JavaScript, no library).
 *
 * The three Redux ideas are all here:
 *   1. ONE store holds the whole shared state.
 *   2. State is changed only by dispatching ACTIONS ({ type, ... }).
 *   3. A pure REDUCER function (oldState, action) -> newState decides how state changes.
 * Components subscribe() to be told when the state changed, then re-render.
 *
 * It follows the same API as the Redux library (createStore, getState, dispatch, subscribe),
 * so it can be replaced by `import { createStore } from "redux"` without touching the pages.
 * It is hand-written here because the Content-Security-Policy only allows scripts from our own origin.
 */
(function (global) {
    "use strict";

    function createStore(reducer, preloadedState) {
        let state = preloadedState;
        const listeners = [];

        function getState() {
            return state;
        }

        function dispatch(action) {
            state = reducer(state, action);
            listeners.slice().forEach(function (listener) { listener(); });
            return action;
        }

        function subscribe(listener) {
            listeners.push(listener);
            return function unsubscribe() {
                const i = listeners.indexOf(listener);
                if (i >= 0) { listeners.splice(i, 1); }
            };
        }

        dispatch({ type: "@@INIT" });
        return { getState: getState, dispatch: dispatch, subscribe: subscribe };
    }

    global.CCStore = { createStore: createStore };
})(window);
