import { BrowserRouter, Routes, Route } from "react-router-dom";

import Login from "./pages/Login";
import Dashboard from "./pages/Dashboard";
import CategoryManagement from "./pages/CategoryManagement";
import UserManagement from "./pages/users/UserManagement";
import AuditLogs from "./pages/audit/AuditLogs";
import SalesManagement from "./pages/SalesManagement";
import POS from "./pages/POS";
import SalesHistory from "./pages/SalesHistory";
import Invoice from "./pages/Invoice";
import PurchaseManagement from "./pages/PurchaseManagement";
import SalesReturns from "./pages/returns/SalesReturns";
import ReturnDetails from "./pages/returns/ReturnDetails";
import MainLayout from "./layouts/MainLayout";
import ProtectedRoute from "./routes/ProtectedRoute";
import { AuthProvider } from "./context/AuthContext.jsx";

function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<Login />} />

          <Route element={<ProtectedRoute />}>
            <Route element={<MainLayout />}>
              <Route path="/" element={<Dashboard />} />

              <Route path="/categories" element={<CategoryManagement />} />
              <Route path="/users" element={<UserManagement />} />
              <Route path="/audit-logs" element={<AuditLogs />} />
              <Route path="/purchases" element={<PurchaseManagement />} />
              <Route path="/sales" element={<SalesManagement />} />
              <Route path="/sales/pos" element={<POS />} />
              <Route path="/sales/history" element={<SalesHistory />} />
              <Route path="/sales/invoice/:id" element={<Invoice />} />

              <Route path="/returns" element={<SalesReturns />} />
              <Route path="/returns/:id" element={<ReturnDetails />} />
            </Route>
          </Route>
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;