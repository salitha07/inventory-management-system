
import { useEffect, useState } from "react";
import "./Dashboard.css";

import {
  getDashboardSummary,
  getLowStockAlerts,
  getRecentActivity,
} from "../services/dashboardService";
import { subscribeToDashboardDataChanges } from "../utils/dashboardRefresh.js";

const initialSummary = {
  todaySales: null,
  monthlySales: null,
  purchaseSummary: null,
  totalProducts: null,
  lowStockCount: null,
};

const formatCurrency = (value) => {
  if (value === null || value === undefined) return "—";

  return `Rs. ${Number(value).toLocaleString("en-LK", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;
};

const formatDate = (value) => {
  if (!value) return "—";

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return "—";

  return date.toLocaleString("en-LK", {
    dateStyle: "medium",
    timeStyle: "short",
  });
};

const formatNumber = (value) => {
  if (value === null || value === undefined) return "—";

  return Number(value).toLocaleString("en-LK");
};

const getStatusClass = (status) => {
  switch (status) {
    case "OUT_OF_STOCK":
      return "out-of-stock";

    case "LOW_STOCK":
      return "low-stock";

    case "REORDER_LEVEL":
      return "reorder-level";

    default:
      return "unknown-status";
  }
};

const getStatusLabel = (status) => {
  switch (status) {
    case "OUT_OF_STOCK":
      return "Out of Stock";

    case "LOW_STOCK":
      return "Low Stock";

    case "REORDER_LEVEL":
      return "Reorder Level";

    default:
      return status || "Unknown";
  }
};

function Dashboard() {
  const [summary, setSummary] = useState(initialSummary);
  const [recentActivities, setRecentActivities] = useState([]);
  const [lowStockAlerts, setLowStockAlerts] = useState([]);

  const [summaryLoading, setSummaryLoading] = useState(true);
  const [activityLoading, setActivityLoading] = useState(true);
  const [lowStockLoading, setLowStockLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);

  const [summaryError, setSummaryError] = useState("");
  const [activityError, setActivityError] = useState("");
  const [lowStockError, setLowStockError] = useState("");

  useEffect(() => {
    let isMounted = true;
    let requestId = 0;
    let refreshTimer;

    const loadDashboard = async (isRefresh = false) => {
      const currentRequestId = ++requestId;

      if (isRefresh) {
        setRefreshing(true);
      }

      setSummaryError("");
      setActivityError("");
      setLowStockError("");

      const [summaryResult, activityResult, lowStockResult] =
        await Promise.allSettled([
          getDashboardSummary(),
          getRecentActivity(),
          getLowStockAlerts(),
        ]);

      if (!isMounted || currentRequestId !== requestId) {
        return;
      }

      if (
        summaryResult.status === "fulfilled"
        && summaryResult.value
        && typeof summaryResult.value === "object"
        && !Array.isArray(summaryResult.value)
      ) {
        setSummary({
          ...initialSummary,
          ...summaryResult.value,
        });
      } else {
        if (summaryResult.status === "rejected") {
          console.error("Dashboard summary error:", summaryResult.reason);
        }
        setSummaryError("Unable to load dashboard summary.");
      }

      if (
        activityResult.status === "fulfilled"
        && Array.isArray(activityResult.value)
      ) {
        setRecentActivities(activityResult.value);
      } else {
        if (activityResult.status === "rejected") {
          console.error("Recent activity error:", activityResult.reason);
        }
        setActivityError("Unable to load recent activity.");
      }

      if (
        lowStockResult.status === "fulfilled"
        && Array.isArray(lowStockResult.value)
      ) {
        setLowStockAlerts(lowStockResult.value);
      } else {
        if (lowStockResult.status === "rejected") {
          console.error("Low-stock alerts unavailable:", lowStockResult.reason);
        }
        setLowStockError(
          lowStockResult.status === "rejected"
            && lowStockResult.reason?.response?.status === 503
            ? "Inventory data is currently unavailable. Try again later."
            : "Unable to load low-stock alerts."
        );
      }

      setSummaryLoading(false);
      setActivityLoading(false);
      setLowStockLoading(false);
      setRefreshing(false);
    };

    const unsubscribe = subscribeToDashboardDataChanges(() => {
      window.clearTimeout(refreshTimer);
      refreshTimer = window.setTimeout(() => {
        loadDashboard(true);
      }, 100);
    });

    loadDashboard();

    return () => {
      isMounted = false;
      requestId += 1;
      window.clearTimeout(refreshTimer);
      unsubscribe();
    };
  }, []);

  // Dashboard summary cards
  const summaryCards = [
    {
      title: "Today's Sales",
      value: formatCurrency(summary.todaySales),
      description: "Sales recorded today",
      icon: "$",
      color: "blue",
    },
    {
      title: "Monthly Sales",
      value: formatCurrency(summary.monthlySales),
      description: "Sales for this month",
      icon: "M",
      color: "purple",
    },
    {
      title: "Purchase Summary",
      value: formatCurrency(summary.purchaseSummary),
      description: "Received purchases (all time)",
      icon: "P",
      color: "orange",
    },
    {
      title: "Total Products",
      value: formatNumber(summary.totalProducts),
      description: "Products in inventory",
      icon: "T",
      color: "green",
    },
    {
      title: "Low Stock Items",
      value: formatNumber(summary.lowStockCount),
      description: "Products requiring attention",
      icon: "!",
      color: "red",
    },
  ];

  // Recent activity sections
  const activitySections = [
    {
      title: "Recent Sales",
      subtitle: "Latest sales transactions",
      icon: "$",
      type: "sales",
      activityType: "SALE",
    },
    {
      title: "Recent Purchases",
      subtitle: "Latest purchase records",
      icon: "P",
      type: "purchases",
      activityType: "PURCHASE",
    },
    {
      title: "Stock Movements",
      subtitle: "Latest inventory movements",
      icon: "↔",
      type: "stock",
      activityType: "STOCK_MOVEMENT",
    },
  ];

  // Render recent activities by type
  const renderActivity = (section) => {
    if (activityLoading) {
      return (
        <div className="empty-state">
          <p>Loading recent activity...</p>
        </div>
      );
    }

    if (activityError) {
      return (
        <div className="empty-state">
          <p>{activityError}</p>
        </div>
      );
    }

    const filteredActivities = recentActivities.filter(
      (activity) => activity.activityType === section.activityType
    );

    if (filteredActivities.length === 0) {
      return (
        <div className="empty-state">
          <p>No recent {section.type === "stock" ? "stock movements" : section.type}.</p>
          <span>Records will appear here when available.</span>
        </div>
      );
    }

    return (
      <div className="dashboard-activity-list">
        {filteredActivities.map((activity) => (
          <div
            className="dashboard-activity-item"
            key={`${activity.activityType}-${activity.id}`}
          >
            <div>
              <strong>
                {activity.referenceNumber || section.title}
              </strong>

              <p>
                {activity.description || "Activity recorded"}
              </p>

              <span>{formatDate(activity.activityDate)}</span>
            </div>

            {activity.amount !== null &&
              activity.amount !== undefined && (
                <strong>{formatCurrency(activity.amount)}</strong>
              )}
          </div>
        ))}
      </div>
    );
  };

  // Render low-stock alerts
  const renderLowStockContent = () => {
    if (lowStockLoading) {
      return (
        <tr>
          <td colSpan="5" className="table-empty-state">
            <strong>Loading low-stock alerts...</strong>
            <span>Checking inventory data.</span>
          </td>
        </tr>
      );
    }

    if (lowStockError) {
      return (
        <tr>
          <td colSpan="5" className="table-empty-state">
            <strong>Low-stock alerts unavailable</strong>
            <span>{lowStockError}</span>
          </td>
        </tr>
      );
    }

    if (lowStockAlerts.length === 0) {
      return (
        <tr>
          <td colSpan="5" className="table-empty-state">
            <strong>No low-stock alerts</strong>
            <span>
              No products currently require inventory attention.
            </span>
          </td>
        </tr>
      );
    }

    return lowStockAlerts.map((product) => (
      <tr key={product.productId}>
        <td className="alert-product-name">
          {product.productName || "Unnamed Product"}
        </td>

        <td>{product.sku || "—"}</td>

        <td>{formatNumber(product.currentQuantity)}</td>

        <td>{formatNumber(product.reorderLevel)}</td>

        <td>
          <span
            className={`alert-status ${getStatusClass(
              product.alertStatus
            )}`}
          >
            {getStatusLabel(product.alertStatus)}
          </span>
        </td>
      </tr>
    ));
  };

  return (
    <div className="dashboard-page">
      {/* Dashboard heading */}
      <div className="dashboard-heading">
        <div>
          <p className="dashboard-eyebrow">OVERVIEW</p>

          <h1>Dashboard</h1>

          <p className="dashboard-description">
            Monitor your business performance and inventory activities.
          </p>
        </div>

        <div className="dashboard-status">
          <span className="status-dot" />
          {refreshing ? "Refreshing dashboard..." : "Dashboard"}
        </div>
      </div>

      {/* Business summary */}
      <section className="summary-section">
        <div className="section-heading">
          <div>
            <h2>Business Summary</h2>
            <p>Key figures from your inventory system</p>
          </div>
        </div>

        {summaryError && (
          <p className="dashboard-error" role="alert">
            {summaryError}
          </p>
        )}

        <div className="summary-grid">
          {summaryCards.map((card) => (
            <article className="summary-card" key={card.title}>
              <div className="summary-card-top">
                <span className={`summary-icon ${card.color}`}>
                  {card.icon}
                </span>

                <span className="summary-menu">...</span>
              </div>

              <p className="summary-title">{card.title}</p>

              <h3 className="summary-value">
                {summaryLoading ? "Loading..." : card.value}
              </h3>

              <p className="summary-description">
                {card.description}
              </p>
            </article>
          ))}
        </div>
      </section>

      {/* Recent activity */}
      <section className="activity-section">
        <div className="section-heading">
          <div>
            <h2>Recent Activity</h2>
            <p>Keep track of the latest business operations</p>
          </div>
        </div>

        <div className="activity-grid">
          {activitySections.map((section) => (
            <article className="activity-card" key={section.title}>
              <div className="activity-card-heading">
                <div className="activity-icon">
                  {section.icon}
                </div>

                <div>
                  <h3>{section.title}</h3>
                  <p>{section.subtitle}</p>
                </div>
              </div>

              {renderActivity(section)}
            </article>
          ))}
        </div>
      </section>

      {/* Low-stock alerts */}
      <section className="alerts-section">
        <div className="section-heading">
          <div>
            <h2>Low Stock Alerts</h2>
            <p>Products that need inventory attention</p>
          </div>

          <span className="alert-label">Inventory Alerts</span>
        </div>

        <div className="alerts-table-wrapper">
          <table className="alerts-table">
            <thead>
              <tr>
                <th>Product</th>
                <th>SKU</th>
                <th>Current Quantity</th>
                <th>Reorder Level</th>
                <th>Status</th>
              </tr>
            </thead>

            <tbody>{renderLowStockContent()}</tbody>
          </table>
        </div>
      </section>

      {/* Footer */}
      <footer className="dashboard-footer">
        Bajaj Inventory Management System
        <span>Dashboard Module</span>
      </footer>
    </div>
  );
}

export default Dashboard;
