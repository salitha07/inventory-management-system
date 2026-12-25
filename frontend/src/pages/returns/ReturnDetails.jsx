import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { getSalesReturnById } from "../../services/returnService";
import "./ReturnDetails.css";

function formatDate(value) {
  if (!value) return "—";
  return new Date(value).toLocaleString();
}

function formatAmount(value) {
  return Number(value || 0).toLocaleString(undefined, {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

function ReturnDetails() {
  const { id } = useParams();
  const navigate = useNavigate();
  const [salesReturn, setSalesReturn] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;

    const loadReturn = async () => {
      setLoading(true);
      setError("");

      try {
        const data = await getSalesReturnById(id);
        if (active) setSalesReturn(data);
      } catch (err) {
        if (active) {
          setError(
            err.response?.data?.message ||
            "Unable to load return details."
          );
        }
      } finally {
        if (active) setLoading(false);
      }
    };

    loadReturn();

    return () => {
      active = false;
    };
  }, [id]);

  if (loading) {
    return (
      <div className="return-details-page">
        <p>Loading return details...</p>
      </div>
    );
  }

  if (error || !salesReturn) {
    return (
      <div className="return-details-page">
        <button
          type="button"
          className="return-back-button"
          onClick={() => navigate("/returns")}
        >
          Back to Returns
        </button>
        <div className="return-details-error" role="alert">
          {error || "Sales return not found."}
        </div>
      </div>
    );
  }

  return (
    <div className="return-details-page">
      <div className="return-details-header">
        <div>
          <button
            type="button"
            className="return-back-button"
            onClick={() => navigate("/returns")}
          >
            ← Back to Returns
          </button>
          <h1>Return Details</h1>
          <p>{salesReturn.returnNumber}</p>
        </div>

        <span className={`return-status return-status-${String(salesReturn.status || "").toLowerCase()}`}>
          {salesReturn.status}
        </span>
      </div>

      <section className="return-info-grid">
        <div className="return-info-card">
          <span>Original Sale</span>
          <strong>{salesReturn.originalSaleNumber || `Sale #${salesReturn.saleId}`}</strong>
        </div>
        <div className="return-info-card">
          <span>Return Type</span>
          <strong>{salesReturn.returnType}</strong>
        </div>
        <div className="return-info-card">
          <span>Return Date</span>
          <strong>{formatDate(salesReturn.returnDate)}</strong>
        </div>
        <div className="return-info-card">
          <span>Processed By</span>
          <strong>{salesReturn.processedByName || "—"}</strong>
        </div>
      </section>

      <section className="return-details-section">
        <h2>Return Information</h2>
        <div className="return-information-list">
          <div>
            <span>Reason</span>
            <strong>{salesReturn.reason || "Not provided"}</strong>
          </div>
          <div>
            <span>Refund Amount</span>
            <strong>{formatAmount(salesReturn.refundAmount)}</strong>
          </div>
          <div>
            <span>Refund Method</span>
            <strong>{salesReturn.refundMethod || "—"}</strong>
          </div>
          <div>
            <span>Exchange Sale</span>
            <strong>{salesReturn.exchangeSaleNumber || "—"}</strong>
          </div>
        </div>
      </section>

      <section className="return-details-section">
        <h2>Returned Products</h2>
        <div className="return-items-table-container">
          <table className="return-items-table">
            <thead>
              <tr>
                <th>Sale Item ID</th>
                <th>Product ID</th>
                <th>Quantity Returned</th>
                <th>Unit Refund</th>
                <th>Line Refund</th>
              </tr>
            </thead>
            <tbody>
              {(salesReturn.items || []).length === 0 ? (
                <tr>
                  <td colSpan="5" className="return-items-empty">
                    No returned items recorded.
                  </td>
                </tr>
              ) : (
                salesReturn.items.map((item) => (
                  <tr key={item.id}>
                    <td>{item.saleItemId}</td>
                    <td>{item.productId}</td>
                    <td>{item.quantity}</td>
                    <td>{formatAmount(item.unitRefundAmount)}</td>
                    <td>{formatAmount(item.lineRefundAmount)}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}

export default ReturnDetails;