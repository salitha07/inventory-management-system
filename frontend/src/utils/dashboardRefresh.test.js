import assert from "node:assert/strict";
import { afterEach, describe, it } from "node:test";
import {
  notifyDashboardDataChanged,
  runDashboardMutation,
  subscribeToDashboardDataChanges,
} from "./dashboardRefresh.js";

const originalWindow = globalThis.window;

afterEach(() => {
  if (originalWindow === undefined) {
    delete globalThis.window;
  } else {
    globalThis.window = originalWindow;
  }
});

describe("dashboard refresh notifications", () => {
  it("notifies active dashboard subscribers after a data change", () => {
    globalThis.window = new EventTarget();
    let notifications = 0;
    subscribeToDashboardDataChanges(() => {
      notifications += 1;
    });

    notifyDashboardDataChanged();

    assert.equal(notifications, 1);
  });

  it("stops notifying after the subscriber unsubscribes", () => {
    globalThis.window = new EventTarget();
    let notifications = 0;
    const unsubscribe = subscribeToDashboardDataChanges(() => {
      notifications += 1;
    });

    unsubscribe();
    notifyDashboardDataChanged();

    assert.equal(notifications, 0);
  });

  it("is safe to notify when there is no browser window", () => {
    delete globalThis.window;

    assert.doesNotThrow(notifyDashboardDataChanged);
  });

  it("notifies subscribers after a successful business mutation", async () => {
    globalThis.window = new EventTarget();
    let notifications = 0;
    subscribeToDashboardDataChanges(() => {
      notifications += 1;
    });

    const result = await runDashboardMutation(
      async () => ({ id: 21 })
    );

    assert.deepEqual(result, { id: 21 });
    assert.equal(notifications, 1);
  });

  it("does not notify subscribers when a business mutation fails", async () => {
    globalThis.window = new EventTarget();
    let notifications = 0;
    subscribeToDashboardDataChanges(() => {
      notifications += 1;
    });

    await assert.rejects(
      runDashboardMutation(async () => {
        throw new Error("Request failed");
      }),
      /Request failed/
    );
    assert.equal(notifications, 0);
  });
});
