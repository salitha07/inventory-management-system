import { BrowserRouter, Routes, Route } from "react-router-dom";

import Login from "./pages/Login";
import Dashboard from "./pages/Dashboard";

import UserManagement from "./pages/users/UserManagement";
import AuditLogs from "./pages/audit/AuditLogs";

import SalesManagement from "./pages/SalesManagement";
import POS from "./pages/POS";
import SalesHistory from "./pages/SalesHistory";
import Invoice from "./pages/Invoice";
import CustomerManagement from "./pages/customers/CustomerManagement";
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
                    {/* Public Routes */}
                    <Route path="/login" element={<Login />} />

                    {/* Protected Routes */}
                    <Route element={<ProtectedRoute />}>
                        <Route element={<MainLayout />}>
                            {/* Dashboard */}
                            <Route path="/" element={<Dashboard />} />

                            {/* User Management */}
                            <Route path="/users" element={<UserManagement />} />

                            {/* Audit Logs */}
                            <Route path="/audit-logs" element={<AuditLogs />} />

                            {/* Sales Management */}
                            <Route path="/sales" element={<SalesManagement />} />
                            <Route path="/sales/pos" element={<POS />} />
                            <Route path="/sales/history" element={<SalesHistory />} />
                            <Route path="/sales/invoice/:id" element={<Invoice />} />

                            {/* Customer Management */}
                            <Route path="/customers" element={<CustomerManagement />} />

                            {/* Sales Returns */}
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