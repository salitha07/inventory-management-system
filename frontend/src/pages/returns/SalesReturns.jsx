import { useCallback, useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  createSalesReturn,
  getSalesReturns,
} from "../../services/returnService";
import { getSaleById } from "../../services/salesService";
import "./SalesReturns.css";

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

function SalesReturns() {
  const navigate = useNavigate();

  const [returns, setReturns] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const [saleId, setSaleId] = useState("");
  const [sale, setSale] = useState(null);
  const [saleLoading, setSaleLoading] = useState(false);
  const [saleError, setSaleError] = useState("");
  const [returnType, setReturnType] = useState("REFUND");
  const [reason, setReason] = useState("");
  const [refundMethod, setRefundMethod] = useState("CASH");
  const [exchangeSaleId, setExchangeSaleId] = useState("");
  const [selectedItems, setSelectedItems] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState("");
  const [formSuccess, setFormSuccess] = useState("");

  const loadReturns = useCallback(async () => {
    setLoading(true);
    setError("");

    try {
      const data = await getSalesReturns({
        page,
        size: 10,
        sort: "returnDate,desc",
      });

      setReturns(data.content || []);
      setTotalPages(data.totalPages || 0);
      setTotalElements(data.totalElements || 0);
    } catch (err) {
      setError(
        err.response?.data?.message ||
        "Unable to load sales returns. Please try again."
      );
    } finally {
      setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    let cancelled = false;

    Promise.resolve().then(() => {
      if (!cancelled) loadReturns();
    });

    return () => {
      cancelled = true;
    };
  }, [loadReturns]);

  const handleLoadSale = async (event) => {
    event.preventDefault();
    setSaleError("");
    setFormError("");
    setFormSuccess("");
    setSale(null);
    setSelectedItems({});

    if (!saleId.trim() || !Number.isSafeInteger(Number(saleId)) || Number(saleId) <= 0) {
      setSaleError("Enter a valid original sale ID.");
      return;
    }

    setSaleLoading(true);

    try {
      const data = await getSaleById(saleId.trim());
      setSale(data);
    } catch (err) {
      setSaleError(
        err.response?.data?.message || "Unable to find that sale."
      );
    } finally {
      setSaleLoading(false);
    }
  };

  const handleItemSelection = (itemId, checked) => {
    setSelectedItems((current) => {
      const next = { ...current };

      if (checked) {
        next[itemId] = 1;
      } else {
        delete next[itemId];
      }

      return next;
    });
  };

  const handleQuantityChange = (itemId, quantity) => {
    setSelectedItems((current) => ({
      ...current,
      [itemId]: quantity,
    }));
  };

  const handleSubmitReturn = async (event) => {
    event.preventDefault();
    setFormError("");
    setFormSuccess("");

    const items = Object.entries(selectedItems).map(([itemId, quantity]) => ({
      saleItemId: Number(itemId),
      quantity: Number(quantity),
    }));

    if (!sale || items.length === 0) {
      setFormError("Select at least one product to return.");
      return;
    }

    if (items.some((item) => !Number.isInteger(item.quantity) || item.quantity <= 0)) {
      setFormError("Every selected product must have a valid return quantity.");
      return;
    }

    if (
      returnType === "EXCHANGE" &&
      (!exchangeSaleId.trim() ||
        !Number.isSafeInteger(Number(exchangeSaleId)) ||
        Number(exchangeSaleId) <= 0)
    ) {
      setFormError("Enter a valid replacement sale ID.");
      return;
    }

    const request = {
      saleId: sale.id,
      returnType,
      reason: reason.trim() || null,
      items,
      ...(returnType === "REFUND"
        ? { refundMethod }
        : { exchangeSaleId: Number(exchangeSaleId) }),
    };

    setSubmitting(true);

    try {
      await createSalesReturn(request);

      setFormSuccess("Sales return recorded and stock restoration completed.");
      setSale(null);
      setSaleId("");
      setSelectedItems({});
      setReason("");
      setExchangeSaleId("");
      setReturnType("REFUND");
      setRefundMethod("CASH");

      setPage(0);
      await loadReturns();
    } catch (err) {
      setFormError(
        err.response?.data?.message ||
        "Unable to process this return. Please check the details and try again."
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="sales-returns-page">
      <div className="returns-page-header">
        <div>
          <h1>Sales Returns</h1>
          <p>Process customer refunds and exchanges, and view recorded returns.</p>
        </div>
        <div className="returns-total">
          <span>Total Records</span>
          <strong>{totalElements}</strong>
        </div>
      </div>

      <section className="return-form-section">
        <h2>Process a Customer Return</h2>
        <p>Enter the original sale ID to retrieve its purchased products.</p>

        <form className="return-sale-lookup" onSubmit={handleLoadSale}>
          <label htmlFor="original-sale-id">Original Sale ID</label>
          <div className="return-lookup-controls">
            <input
              id="original-sale-id"
              type="number"
              min="1"
              value={saleId}
              onChange={(event) => setSaleId(event.target.value)}
              placeholder="Enter sale ID"
              required
            />
            <button type="submit" disabled={saleLoading}>
              {saleLoading ? "Loading..." : "Load Sale"}
            </button>
          </div>
        </form>

        {saleError && <div className="returns-error" role="alert">{saleError}</div>}

        {sale && (
          <form className="return-create-form" onSubmit={handleSubmitReturn}>
            <div className="return-sale-summary">
              <div>
                <span>Sale Number</span>
                <strong>{sale.saleNumber}</strong>
              </div>
              <div>
                <span>Sale Date</span>
                <strong>{formatDate(sale.saleDate)}</strong>
              </div>
              <div>
                <span>Sale Status</span>
                <strong>{sale.status}</strong>
              </div>
              <div>
                <span>Sale Total</span>
                <strong>{formatAmount(sale.total)}</strong>
              </div>
            </div>

            <h3>Select Products and Quantities</h3>
            <div className="returns-table-container">
              <table className="returns-table return-select-table">
                <thead>
                  <tr>
                    <th>Select</th>
                    <th>Product</th>
                    <th>Part Number</th>
                    <th>Purchased Quantity</th>
                    <th>Unit Price</th>
                    <th>Return Quantity</th>
                  </tr>
                </thead>
                <tbody>
                  {(sale.items || []).map((item) => {
                    const selected = Object.prototype.hasOwnProperty.call(
                      selectedItems,
                      String(item.id)
                    );

                    return (
                      <tr key={item.id}>
                        <td>
                          <input
                            type="checkbox"
                            checked={selected}
                            onChange={(event) =>
                              handleItemSelection(item.id, event.target.checked)
                            }
                            aria-label={`Select ${item.productName || `item ${item.id}`}`}
                          />
                        </td>
                        <td>{item.productName || `Product #${item.productId}`}</td>
                        <td>{item.partNumber || "—"}</td>
                        <td>{item.quantity}</td>
                        <td>{formatAmount(item.unitSellingPrice)}</td>
                        <td>
                          {selected ? (
                            <input
                              className="return-quantity-input"
                              type="number"
                              min="1"
                              max={item.quantity}
                              value={selectedItems[item.id]}
                              onChange={(event) =>
                                handleQuantityChange(item.id, event.target.value)
                              }
                              required
                            />
                          ) : (
                            "—"
                          )}
                        </td>
                      </tr>
                    );
                  })}
                  {(!sale.items || sale.items.length === 0) && (
                    <tr>
                      <td colSpan="6" className="returns-empty">
                        This sale has no items.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>

            <div className="return-form-grid">
              <div className="return-form-field">
                <label htmlFor="return-type">Return Type</label>
                <select
                  id="return-type"
                  value={returnType}
                  onChange={(event) => setReturnType(event.target.value)}
                >
                  <option value="REFUND">Monetary Refund</option>
                  <option value="EXCHANGE">Product Exchange</option>
                </select>
              </div>

              {returnType === "REFUND" ? (
                <div className="return-form-field">
                  <label htmlFor="refund-method">Refund Method</label>
                  <select
                    id="refund-method"
                    value={refundMethod}
                    onChange={(event) => setRefundMethod(event.target.value)}
                  >
                    <option value="CASH">Cash</option>
                    <option value="CARD">Card</option>
                    <option value="QR_PAYMENT">QR Payment</option>
                    <option value="UPI">UPI</option>
                    <option value="BANK_TRANSFER">Bank Transfer</option>
                    <option value="CREDIT">Credit</option>
                  </select>
                </div>
              ) : (
                <div className="return-form-field">
                  <label htmlFor="exchange-sale-id">Replacement Sale ID</label>
                  <input
                    id="exchange-sale-id"
                    type="number"
                    min="1"
                    value={exchangeSaleId}
                    onChange={(event) => setExchangeSaleId(event.target.value)}
                    placeholder="Create replacement sale in POS first"
                    required
                  />
                </div>
              )}

              <div className="return-form-field return-reason-field">
                <label htmlFor="return-reason">Reason (Optional)</label>
                <textarea
                  id="return-reason"
                  maxLength="500"
                  rows="3"
                  value={reason}
                  onChange={(event) => setReason(event.target.value)}
                  placeholder="Enter the reason for the return"
                />
              </div>
            </div>

            {returnType === "EXCHANGE" && (
              <p className="return-exchange-note">
                Create the replacement sale through the normal POS checkout
                before submitting this exchange. The replacement sale ID is
                required to link both transactions.
              </p>
            )}

            {formError && <div className="returns-error" role="alert">{formError}</div>}
            {formSuccess && <div className="return-form-success" role="status">{formSuccess}</div>}

            <button
              type="submit"
              className="return-submit-button"
              disabled={submitting || !sale.items?.length}
            >
              {submitting ? "Processing..." : "Process Return"}
            </button>
          </form>
        )}
      </section>

      {error && (
        <div className="returns-error" role="alert">
          {error}
          <button type="button" onClick={loadReturns}>Retry</button>
        </div>
      )}

      <div className="returns-history-heading">
        <h2>Return History</h2>
      </div>

      <div className="returns-table-container">
        <table className="returns-table">
          <thead>
            <tr>
              <th>Return Number</th>
              <th>Original Sale</th>
              <th>Type</th>
              <th>Status</th>
              <th>Refund Amount</th>
              <th>Processed By</th>
              <th>Return Date</th>
              <th>Action</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr>
                <td colSpan="8" className="returns-empty">
                  Loading sales returns...
                </td>
              </tr>
            ) : returns.length === 0 ? (
              <tr>
                <td colSpan="8" className="returns-empty">
                  No sales returns found.
                </td>
              </tr>
            ) : (
              returns.map((item) => (
                <tr key={item.id}>
                  <td className="return-number">{item.returnNumber}</td>
                  <td>{item.originalSaleNumber || `Sale #${item.saleId}`}</td>
                  <td>
                    <span className={`return-type return-type-${String(item.returnType || "").toLowerCase()}`}>
                      {item.returnType || "—"}
                    </span>
                  </td>
                  <td>
                    <span className={`return-status return-status-${String(item.status || "").toLowerCase()}`}>
                      {item.status || "—"}
                    </span>
                  </td>
                  <td>{formatAmount(item.refundAmount)}</td>
                  <td>{item.processedByName || "—"}</td>
                  <td>{formatDate(item.returnDate)}</td>
                  <td>
                    <button
                      type="button"
                      className="return-view-button"
                      onClick={() => navigate(`/returns/${item.id}`)}
                    >
                      View Details
                    </button>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      <div className="returns-pagination">
        <span>
          Page {totalPages === 0 ? 0 : page + 1} of {totalPages}
        </span>
        <div>
          <button
            type="button"
            onClick={() => setPage((current) => Math.max(0, current - 1))}
            disabled={loading || page === 0}
          >
            Previous
          </button>
          <button
            type="button"
            onClick={() => setPage((current) => current + 1)}
            disabled={loading || totalPages === 0 || page + 1 >= totalPages}
          >
            Next
          </button>
        </div>
      </div>
    </div>
  );
}

export default SalesReturns;
