import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import TiempoReal from './components/TiempoReal';
import PrivateRoute from './components/PrivateRoute';
import Login      from './pages/Login';
import RestablecerPassword from './pages/RestablecerPassword';
import PanelEnfermeros from './pages/PanelEnfermeros';
import Dashboard  from './pages/Dashboard';
import Usuarios   from './pages/Usuarios';
import Moviles    from './pages/Moviles';
import Guardias   from './pages/Guardias';
import Incidentes from './pages/Incidentes';
import Perfil     from './pages/Perfil';
import TableroGerencial from './pages/TableroGerencial';
import InventarioMovil from './pages/InventarioMovil';
import ControlMovil from './pages/ControlMovil';
import InformesControl from './pages/InformesControl';
import SolicitudesReposicion from './pages/SolicitudesReposicion';
import DepositoCentral from './pages/DepositoCentral';
import EquiposMedicos from './pages/EquiposMedicos';
import RegistrarReposicionEnfermeria from './pages/RegistrarReposicionEnfermeria';
import ExistenciasMovil from './pages/ExistenciasMovil';
import { ControlMovilEstadoProvider } from './context/ControlMovilEstadoContext';
import { GuardiaCentralProvider } from './context/GuardiaCentralContext';
import CambiarPassword from './pages/CambiarPassword';
import { ConfirmProvider } from './components/ui/ConfirmDialog';

export default function App() {
  return (
    <AuthProvider>
      <TiempoReal />
      <BrowserRouter>
        <ControlMovilEstadoProvider>
          <GuardiaCentralProvider>
          <ConfirmProvider>
          <Routes>
          <Route path="/login"      element={<Login />} />
          <Route path="/cambiar-password" element={<CambiarPassword />} />
          <Route path="/restablecer-password" element={<RestablecerPassword />} />
          <Route path="/dashboard"  element={<PrivateRoute roles={['ADM', 'ENF', 'JEF', 'DES', 'DIR']}><Dashboard /></PrivateRoute>} />
          <Route path="/usuarios"   element={<PrivateRoute roles={['ADM']}><Usuarios /></PrivateRoute>} />
          <Route path="/moviles"    element={<PrivateRoute roles={['ADM']}><Moviles /></PrivateRoute>} />
          <Route path="/guardias"   element={<PrivateRoute roles={['ENF', 'JEF', 'DES']}><Guardias /></PrivateRoute>} />
          <Route path="/panel-enfermeros" element={<PrivateRoute roles={['JEF']}><PanelEnfermeros /></PrivateRoute>} />
          <Route path="/inventario" element={<PrivateRoute roles={['ENF']}><InventarioMovil /></PrivateRoute>} />
          <Route path="/control-movil" element={<PrivateRoute roles={['ENF']}><ControlMovil /></PrivateRoute>} />
          <Route path="/informes-control" element={<PrivateRoute roles={['JEF', 'ADM', 'DIR']}><InformesControl /></PrivateRoute>} />
          <Route path="/existencias-movil" element={<PrivateRoute roles={['JEF']}><ExistenciasMovil /></PrivateRoute>} />
          <Route path="/solicitudes-reposicion/:solicitudId?" element={<PrivateRoute roles={['JEF', 'ADM', 'ENF']}><SolicitudesReposicion /></PrivateRoute>} />
          <Route path="/reposicion-interna-enfermeria" element={<PrivateRoute roles={['JEF', 'ADM']}><RegistrarReposicionEnfermeria /></PrivateRoute>} />
          <Route path="/deposito-central" element={<PrivateRoute roles={['JEF', 'ADM']}><DepositoCentral /></PrivateRoute>} />
          <Route path="/equipos-medicos" element={<PrivateRoute roles={['ADM', 'JEF']}><EquiposMedicos /></PrivateRoute>} />
          <Route path="/asignacion-equipos" element={<PrivateRoute roles={['JEF','ADM']}><Navigate to="/equipos-medicos" replace /></PrivateRoute>} />
          <Route path="/incidentes" element={<PrivateRoute roles={['ENF', 'DES']}><Incidentes /></PrivateRoute>} />
          <Route path="/perfil"     element={<PrivateRoute><Perfil /></PrivateRoute>} />
          <Route path="/tablero" element={<PrivateRoute roles={['DIR', 'ADM']}><TableroGerencial /></PrivateRoute>} />
          {/* Rutas anteriores: Panel de dirección y Métricas UGL se unificaron en el Tablero gerencial */}
          <Route path="/director-dashboard" element={<Navigate to="/tablero" replace />} />
          <Route path="/metricas-ugl" element={<Navigate to="/tablero" replace />} />
          <Route path="*"           element={<Navigate to="/login" replace />} />
          </Routes>
          </ConfirmProvider>
          </GuardiaCentralProvider>
        </ControlMovilEstadoProvider>
      </BrowserRouter>
    </AuthProvider>
  );
}