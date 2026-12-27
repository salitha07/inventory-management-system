const DASHBOARD_DATA_CHANGED = "inventory:dashboard-data-changed";

export function notifyDashboardDataChanged() {
  if (typeof window !== "undefined") {
    window.dispatchEvent(new Event(DASHBOARD_DATA_CHANGED));
  }
}

export async function runDashboardMutation(operation) {
  const result = await operation();
  notifyDashboardDataChanged();
  return result;
}

export function subscribeToDashboardDataChanges(listener) {
  if (typeof window === "undefined") {
    return () => {};
  }

  window.addEventListener(DASHBOARD_DATA_CHANGED, listener);

  return () => {
    window.removeEventListener(DASHBOARD_DATA_CHANGED, listener);
  };
}
