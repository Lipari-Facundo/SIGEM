package com.sigem.backend.service;

import com.sigem.backend.dto.ReposicionEntregaItemDTO;
import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.exception.ResourceNotFoundException;
import com.sigem.backend.dto.ConsumoBatchDTO;
import com.sigem.backend.dto.ConsumoInsumoDTO;
import com.sigem.backend.dto.EstadoControlGuardiaDTO;
import com.sigem.backend.dto.ConsumoItemDTO;
import com.sigem.backend.dto.InsumoStockDTO;
import com.sigem.backend.dto.ItemReposicionDTO;
import com.sigem.backend.dto.ReposicionCreateDTO;
import com.sigem.backend.dto.ReposicionEntregaDTO;
import com.sigem.backend.dto.ReposicionInternaUpdateDTO;
import com.sigem.backend.dto.ReposicionItemDTO;
import com.sigem.backend.dto.SolicitudReposicionDTO;
import com.sigem.backend.dto.ReposicionEntregaHistorialDTO;
import com.sigem.backend.dto.SolicitudReposicionGestionDTO;
import com.sigem.backend.dto.SugerenciaReposicionDTO;
import com.sigem.backend.dto.EquipoOperativoMovilDTO;
import com.sigem.backend.dto.StockDepositoDTO;
import com.sigem.backend.model.ConsumoInsumo;
import com.sigem.backend.model.ControlMovil;
import com.sigem.backend.model.ControlMovilItem;
import com.sigem.backend.model.EstadoReposicion;
import com.sigem.backend.model.Incidente;
import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.Insumo;
import com.sigem.backend.model.Movil;
import com.sigem.backend.model.MovilInsumo;
import com.sigem.backend.model.MovimientoDepositoCentral;
import com.sigem.backend.model.PrioridadReposicion;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.StockDepositoCentral;
import com.sigem.backend.model.StockEstandarMovil;
import com.sigem.backend.model.SolicitudReposicion;
import com.sigem.backend.model.SolicitudReposicionGestion;
import com.sigem.backend.model.SolicitudReposicionItem;
import com.sigem.backend.model.TipoInsumo;
import com.sigem.backend.model.TipoMovil;
import com.sigem.backend.model.TipoMovimientoDeposito;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.ControlMovilRepository;
import com.sigem.backend.repository.ControlMovilItemRepository;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.IncidenteRepository;
import com.sigem.backend.repository.InsumoRepository;
import com.sigem.backend.repository.ConsumoInsumoRepository;
import com.sigem.backend.repository.MovilInsumoRepository;
import com.sigem.backend.repository.MovimientoDepositoCentralRepository;
import com.sigem.backend.repository.StockDepositoCentralRepository;
import com.sigem.backend.repository.StockEstandarMovilRepository;
import com.sigem.backend.repository.SolicitudReposicionItemRepository;
import com.sigem.backend.repository.SolicitudReposicionRepository;
import com.sigem.backend.repository.SolicitudReposicionGestionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class InventarioMovilService {

    private final StockEstandarMovilRepository stockEstandarMovilRepository;
    private final MovilInsumoRepository movilInsumoRepository;
    private final GuardiaRepository guardiaRepository;
    private final InsumoRepository insumoRepository;
    private final IncidenteRepository incidenteRepository;
    private final ConsumoInsumoRepository consumoInsumoRepository;
    private final SolicitudReposicionRepository solicitudReposicionRepository;
    private final SolicitudReposicionItemRepository solicitudReposicionItemRepository;
    private final StockDepositoCentralRepository stockDepositoCentralRepository;
    private final MovimientoDepositoCentralRepository movimientoDepositoCentralRepository;
    private final EquiposOperativosMovilService equiposOperativosMovilService;
    private final ControlMovilRepository controlMovilRepository;
    private final ControlMovilItemRepository controlMovilItemRepository;
    private final SolicitudReposicionGestionRepository solicitudReposicionGestionRepository;
    private final NotificacionService notificacionService;

    public InventarioMovilService(StockEstandarMovilRepository stockEstandarMovilRepository,
                                  MovilInsumoRepository movilInsumoRepository,
                                  GuardiaRepository guardiaRepository,
                                  InsumoRepository insumoRepository,
                                  IncidenteRepository incidenteRepository,
                                  ConsumoInsumoRepository consumoInsumoRepository,
                                  SolicitudReposicionRepository solicitudReposicionRepository,
                                  SolicitudReposicionItemRepository solicitudReposicionItemRepository,
                                  StockDepositoCentralRepository stockDepositoCentralRepository,
                                  MovimientoDepositoCentralRepository movimientoDepositoCentralRepository,
                                  EquiposOperativosMovilService equiposOperativosMovilService,
                                  ControlMovilRepository controlMovilRepository,
                                  ControlMovilItemRepository controlMovilItemRepository,
                                  SolicitudReposicionGestionRepository solicitudReposicionGestionRepository,
                                  NotificacionService notificacionService) {
        this.stockEstandarMovilRepository = stockEstandarMovilRepository;
        this.movilInsumoRepository = movilInsumoRepository;
        this.guardiaRepository = guardiaRepository;
        this.insumoRepository = insumoRepository;
        this.incidenteRepository = incidenteRepository;
        this.consumoInsumoRepository = consumoInsumoRepository;
        this.solicitudReposicionRepository = solicitudReposicionRepository;
        this.solicitudReposicionItemRepository = solicitudReposicionItemRepository;
        this.stockDepositoCentralRepository = stockDepositoCentralRepository;
        this.movimientoDepositoCentralRepository = movimientoDepositoCentralRepository;
        this.equiposOperativosMovilService = equiposOperativosMovilService;
        this.controlMovilRepository = controlMovilRepository;
        this.controlMovilItemRepository = controlMovilItemRepository;
        this.solicitudReposicionGestionRepository = solicitudReposicionGestionRepository;
        this.notificacionService = notificacionService;
    }

    @Transactional(readOnly = true)
    public List<StockDepositoDTO> catalogoReposicionEnfermeria(Usuario solicitante) {
        exigirPermisoReposicionInterna(solicitante);
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        return stockDepositoCentralRepository
                .findByActivoTrueAndInsumoActivoTrueOrderByInsumoCategoriaAscInsumoNombreAsc()
                .stream()
                .map(stock -> {
                    StockDepositoDTO dto = new StockDepositoDTO();
                    dto.setId(stock.getId());
                    dto.setInsumoId(stock.getInsumo().getId());
                    dto.setNombre(stock.getInsumo().getNombre());
                    dto.setCategoria(stock.getInsumo().getCategoria());
                    dto.setTipo(stock.getInsumo().getTipo());
                    dto.setUnidadMedida(stock.getInsumo().getUnidadMedida());
                    dto.setCantidadActual(stock.getCantidadActual());
                    dto.setCantidadMinima(stock.getCantidadMinima());
                    return dto;
                })
                .toList();
    }

    @Transactional
    public SolicitudReposicionDTO crearSolicitudInterna(Usuario solicitante, ReposicionCreateDTO dto) {
        exigirPermisoReposicionInterna(solicitante);
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        if (solicitante.getId() == null) {
            throw new IllegalArgumentException("No se pudo identificar al usuario autenticado");
        }
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new IllegalArgumentException("Agregá al menos un insumo a la solicitud");
        }

        Map<Long, Integer> cantidadesPorInsumo = new LinkedHashMap<>();
        Map<Long, StockDepositoCentral> stockPorInsumo = new LinkedHashMap<>();
        for (ReposicionItemDTO item : dto.getItems()) {
            if (item == null || item.getInsumoId() == null
                    || item.getCantidad() == null || item.getCantidad() <= 0) {
                throw new IllegalArgumentException("Cada insumo debe tener una cantidad mayor a cero");
            }
            if (cantidadesPorInsumo.putIfAbsent(item.getInsumoId(), item.getCantidad()) != null) {
                throw new IllegalArgumentException("No repitas un insumo en la solicitud");
            }

            StockDepositoCentral stock = stockDepositoCentralRepository
                    .findActiveByInsumoIdForUpdate(item.getInsumoId())
                    .filter(StockDepositoCentral::isActivo)
                    .filter(entry -> entry.getInsumo().isActivo())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "El insumo seleccionado no está autorizado en el depósito central"));
            stockPorInsumo.put(item.getInsumoId(), stock);
        }

        SolicitudReposicion solicitud = new SolicitudReposicion();
        solicitud.setEnfermero(solicitante);
        solicitud.setMovil(null);
        solicitud.setEsInterna(true);
        solicitud.setPrioridad(dto.getPrioridad() == null ? PrioridadReposicion.NORMAL : dto.getPrioridad());
        solicitud.setFecha(LocalDateTime.now());
        solicitud.setEstado(EstadoReposicion.PENDIENTE);
        solicitud.setObservaciones(dto.getObservaciones());
        SolicitudReposicion guardada = solicitudReposicionRepository.save(solicitud);

        cantidadesPorInsumo.forEach((insumoId, cantidad) -> {
            StockDepositoCentral stock = stockPorInsumo.get(insumoId);
            SolicitudReposicionItem item = new SolicitudReposicionItem();
            item.setSolicitud(guardada);
            item.setInsumo(stock.getInsumo());
            item.setCantidadSolicitada(cantidad);
            item.setCantidadEntregada(0);
            item.setCantidadActualAlMomento(stock.getCantidadActual());
            solicitudReposicionItemRepository.save(item);
        });

        return mapearSolicitud(guardada);
    }

    @Transactional(readOnly = true)
    public List<SolicitudReposicionDTO> listarSolicitudesInternas(Usuario solicitante) {
        exigirPermisoReposicionInterna(solicitante);
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        return mapearSolicitudes(
                solicitudReposicionRepository.findByEsInternaTrueAndArchivadoFalseOrderByFechaDesc());
    }

    /** Vista de auditoría del administrador: todas las solicitudes internas, archivadas incluidas. */
    @Transactional(readOnly = true)
    public List<SolicitudReposicionDTO> listarSolicitudesInternasHistorialCompleto() {
        return mapearSolicitudes(solicitudReposicionRepository.findByEsInternaTrueOrderByFechaDesc());
    }

    @Transactional(readOnly = true)
    public List<SolicitudReposicionDTO> listarSolicitudesInternasArchivadas(Usuario solicitante) {
        exigirPermisoReposicionInterna(solicitante);
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        return mapearSolicitudes(
                solicitudReposicionRepository.findByEsInternaTrueAndArchivadoTrueOrderByFechaDesc());
    }

    @Transactional
    public SolicitudReposicionDTO alternarArchivoSolicitudInterna(Long solicitudId, Usuario solicitante) {
        exigirPermisoReposicionInterna(solicitante);
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        SolicitudReposicion solicitud = solicitudReposicionRepository.findByIdForUpdate(solicitudId)
                .filter(SolicitudReposicion::isEsInterna)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la solicitud interna"));
        solicitud.setArchivado(!solicitud.isArchivado());
        return mapearSolicitud(solicitudReposicionRepository.save(solicitud));
    }

    @Transactional
    public SolicitudReposicionDTO actualizarSolicitudInterna(
            Long solicitudId, Usuario solicitante, ReposicionInternaUpdateDTO dto) {
        exigirPermisoReposicionInterna(solicitante);
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        if (dto == null || dto.getPrioridad() == null
                || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new IllegalArgumentException("La prioridad y al menos un insumo son obligatorios");
        }

        SolicitudReposicion solicitud = solicitudReposicionRepository.findByIdForUpdate(solicitudId)
                .filter(SolicitudReposicion::isEsInterna)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la solicitud interna"));
        if (solicitud.getFecha() == null
                || solicitud.getFecha().isBefore(LocalDateTime.now().minusMinutes(10))) {
            throw new IllegalArgumentException(
                    "El tiempo límite de 10 minutos para modificar la solicitud ha expirado");
        }
        if (solicitud.getEstado() != EstadoReposicion.PENDIENTE) {
            throw new IllegalArgumentException("Solo se pueden modificar solicitudes pendientes");
        }

        Map<Long, Integer> cantidadesPorInsumo = new LinkedHashMap<>();
        Map<Long, StockDepositoCentral> stockPorInsumo = new LinkedHashMap<>();
        for (ReposicionItemDTO requestedItem : dto.getItems()) {
            if (requestedItem == null || requestedItem.getInsumoId() == null
                    || requestedItem.getCantidad() == null || requestedItem.getCantidad() <= 0) {
                throw new IllegalArgumentException("Cada insumo debe tener una cantidad mayor a cero");
            }
            if (cantidadesPorInsumo.putIfAbsent(
                    requestedItem.getInsumoId(), requestedItem.getCantidad()) != null) {
                throw new IllegalArgumentException("No repitas un insumo en la solicitud");
            }

            StockDepositoCentral stock = stockDepositoCentralRepository
                    .findActiveByInsumoIdForUpdate(requestedItem.getInsumoId())
                    .filter(StockDepositoCentral::isActivo)
                    .filter(entry -> entry.getInsumo().isActivo())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "El insumo seleccionado no está autorizado en el depósito central"));
            stockPorInsumo.put(requestedItem.getInsumoId(), stock);
        }

        Map<Long, SolicitudReposicionItem> itemsExistentes = solicitudReposicionItemRepository
                .findBySolicitudId(solicitudId)
                .stream()
                .collect(java.util.stream.Collectors.toMap(
                        item -> item.getInsumo().getId(), item -> item));

        for (SolicitudReposicionItem itemExistente : itemsExistentes.values()) {
            Integer nuevaCantidad = cantidadesPorInsumo.get(itemExistente.getInsumo().getId());
            if (nuevaCantidad == null) {
                solicitudReposicionItemRepository.delete(itemExistente);
            } else {
                itemExistente.setCantidadSolicitada(nuevaCantidad);
                solicitudReposicionItemRepository.save(itemExistente);
            }
        }

        cantidadesPorInsumo.forEach((insumoId, cantidad) -> {
            if (!itemsExistentes.containsKey(insumoId)) {
                StockDepositoCentral stock = stockPorInsumo.get(insumoId);
                SolicitudReposicionItem nuevoItem = new SolicitudReposicionItem();
                nuevoItem.setSolicitud(solicitud);
                nuevoItem.setInsumo(stock.getInsumo());
                nuevoItem.setCantidadSolicitada(cantidad);
                nuevoItem.setCantidadEntregada(0);
                nuevoItem.setCantidadActualAlMomento(stock.getCantidadActual());
                solicitudReposicionItemRepository.save(nuevoItem);
            }
        });

        solicitud.setPrioridad(dto.getPrioridad());
        return mapearSolicitud(solicitudReposicionRepository.save(solicitud));
    }

    /** Detalle de una solicitud interna (insumos pedidos y recibidos). */
    @Transactional(readOnly = true)
    public SolicitudReposicionDTO obtenerSolicitudInterna(Long solicitudId, Usuario solicitante) {
        exigirPermisoReposicionInterna(solicitante);
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        SolicitudReposicion solicitud = solicitudReposicionRepository.findById(solicitudId)
                .filter(SolicitudReposicion::isEsInterna)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la solicitud interna"));
        return mapearSolicitud(solicitud);
    }

    /**
     * Registra la llegada de insumos pedidos en una solicitud interna: suma al stock del depósito
     * central, deja un movimiento INGRESO por insumo y pasa la solicitud a PARCIAL o COMPLETADA.
     * Solo el coordinador (el administrador es revisor).
     */
    @Transactional
    public SolicitudReposicionDTO reabastecerSolicitudInterna(
            Long solicitudId, Usuario coordinador, ReposicionEntregaDTO dto) {
        if (coordinador == null || coordinador.getRol() != Rol.JEF) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Solo el coordinador de enfermería puede reabastecer el depósito central");
        }
        exigirGuardiaCentralActivaSiCoordinador(coordinador);

        SolicitudReposicion solicitud = solicitudReposicionRepository.findByIdForUpdate(solicitudId)
                .filter(SolicitudReposicion::isEsInterna)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la solicitud interna"));
        // Una recepción PARCIAL cierra la solicitud: lo que faltó se pide en una nueva.
        if (solicitud.getEstado() != EstadoReposicion.PENDIENTE
                && solicitud.getEstado() != EstadoReposicion.EN_PROCESO) {
            throw new ResourceConflictException("La solicitud está " + solicitud.getEstado()
                    + ": solo se reabastecen solicitudes pendientes. Lo que faltó se pide en una nueva solicitud");
        }
        if (solicitud.isArchivado()) {
            throw new ResourceConflictException("Desarchivá la solicitud antes de reabastecerla");
        }
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new IllegalArgumentException("Indicá la cantidad recibida de al menos un insumo");
        }

        List<SolicitudReposicionItem> items = solicitudReposicionItemRepository.findBySolicitudId(solicitudId);
        Map<Long, SolicitudReposicionItem> itemsPorId = new LinkedHashMap<>();
        items.forEach(item -> itemsPorId.put(item.getId(), item));

        Map<SolicitudReposicionItem, Integer> recibidos = new LinkedHashMap<>();
        for (ReposicionEntregaItemDTO recibido : dto.getItems()) {
            if (recibido == null || recibido.getItemId() == null || recibido.getCantidad() == null
                    || recibido.getCantidad() < 0) {
                throw new IllegalArgumentException("Las cantidades recibidas deben ser cero o más");
            }
            if (recibido.getCantidad() == 0) continue;
            SolicitudReposicionItem item = itemsPorId.get(recibido.getItemId());
            if (item == null) {
                throw new IllegalArgumentException("Uno de los insumos no pertenece a esta solicitud");
            }
            if (recibidos.containsKey(item)) {
                throw new IllegalArgumentException("No repitas un insumo en la recepción");
            }
            int entregado = item.getCantidadEntregada() == null ? 0 : item.getCantidadEntregada();
            int pendiente = item.getCantidadSolicitada() - entregado;
            if (recibido.getCantidad() > pendiente) {
                throw new IllegalArgumentException("De " + item.getInsumo().getNombre()
                        + " faltan recibir " + pendiente + " unidad(es): no se puede ingresar "
                        + recibido.getCantidad());
            }
            recibidos.put(item, recibido.getCantidad());
        }
        if (recibidos.isEmpty()) {
            throw new IllegalArgumentException("Indicá la cantidad recibida de al menos un insumo");
        }

        StringBuilder detalle = new StringBuilder("Ingreso al depósito central:");
        recibidos.forEach((item, cantidad) -> {
            StockDepositoCentral stock = stockDepositoCentralRepository
                    .findActiveByInsumoIdForUpdate(item.getInsumo().getId())
                    .orElseThrow(() -> new ResourceConflictException("El insumo "
                            + item.getInsumo().getNombre() + " no está activo en el depósito central"));
            int anterior = stock.getCantidadActual();
            stock.setCantidadActual(anterior + cantidad);
            stockDepositoCentralRepository.save(stock);

            MovimientoDepositoCentral movimiento = new MovimientoDepositoCentral();
            movimiento.setStock(stock);
            movimiento.setUsuario(coordinador);
            movimiento.setSolicitud(solicitud);
            movimiento.setTipo(TipoMovimientoDeposito.INGRESO);
            movimiento.setCantidad(cantidad);
            movimiento.setCantidadAnterior(anterior);
            movimiento.setCantidadNueva(stock.getCantidadActual());
            movimiento.setMotivo("Reabastecimiento de la solicitud interna #" + solicitud.getId());
            movimientoDepositoCentralRepository.save(movimiento);

            item.setCantidadEntregada((item.getCantidadEntregada() == null ? 0 : item.getCantidadEntregada()) + cantidad);
            solicitudReposicionItemRepository.save(item);
            detalle.append(' ').append(item.getInsumo().getNombre()).append(" +").append(cantidad).append(';');
        });

        boolean completa = items.stream().allMatch(item ->
                (item.getCantidadEntregada() == null ? 0 : item.getCantidadEntregada()) >= item.getCantidadSolicitada());
        solicitud.setEstado(completa ? EstadoReposicion.COMPLETADA : EstadoReposicion.PARCIAL);
        SolicitudReposicion guardada = solicitudReposicionRepository.save(solicitud);
        guardarGestion(guardada, coordinador, "REABASTECER", detalle.toString(), dto.getObservaciones());
        return mapearSolicitud(guardada);
    }

    @Transactional(readOnly = true)
    public byte[] exportarSolicitudInternaPdf(Long solicitudId, Usuario solicitante) {
        exigirPermisoReposicionInterna(solicitante);
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        SolicitudReposicion solicitud = solicitudReposicionRepository.findById(solicitudId)
                .filter(SolicitudReposicion::isEsInterna)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la solicitud interna"));
        List<SolicitudReposicionItem> items = solicitudReposicionItemRepository.findBySolicitudId(solicitudId);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document();
        try {
            PdfWriter.getInstance(document, output);
            document.open();
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10);
            Paragraph title = new Paragraph("Solicitud interna de reposición", titleFont);
            title.setAlignment(Element.ALIGN_CENTER);
            document.add(title);
            document.add(new Paragraph("Número: " + solicitud.getId(), bodyFont));
            document.add(new Paragraph("Solicitante: " + nombreCompleto(solicitud.getEnfermero()), bodyFont));
            document.add(new Paragraph("Fecha y hora: "
                    + solicitud.getFecha().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")), bodyFont));
            document.add(new Paragraph("Prioridad: " + solicitud.getPrioridad(), bodyFont));
            document.add(new Paragraph("Estado: " + solicitud.getEstado(), bodyFont));
            if (solicitud.getObservaciones() != null && !solicitud.getObservaciones().isBlank()) {
                document.add(new Paragraph("Observaciones: " + solicitud.getObservaciones(), bodyFont));
            }
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[] { 4, 2, 1.5f });
            table.setWidthPercentage(100);
            for (String heading : List.of("Insumo", "Categoría", "Cantidad")) {
                PdfPCell cell = new PdfPCell(new Phrase(heading, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10)));
                table.addCell(cell);
            }
            for (SolicitudReposicionItem item : items) {
                table.addCell(item.getInsumo().getNombre());
                table.addCell(item.getInsumo().getCategoria().name());
                table.addCell(item.getCantidadSolicitada().toString());
            }
            document.add(table);
            document.close();
            return output.toByteArray();
        } catch (DocumentException exception) {
            throw new IllegalStateException("No se pudo generar el PDF de la solicitud", exception);
        } finally {
            if (document.isOpen()) document.close();
        }
    }

    @Transactional
    public void inicializarStockMovil(Movil movil) {
        List<StockEstandarMovil> stockEstandar = stockEstandarMovilRepository
                .findByTipoMovilAndArchivadoFalseAndInsumo_ActivoTrue(movil.getTipoMovil())
                .stream()
                .filter(stock -> stock.getInsumo() != null)
                .toList();

        for (StockEstandarMovil stock : stockEstandar) {
            Insumo insumo = stock.getInsumo();
            if (!movilInsumoRepository.existsByMovilIdAndInsumoId(movil.getId(), insumo.getId())) {
                MovilInsumo movilInsumo = new MovilInsumo();
                movilInsumo.setMovil(movil);
                movilInsumo.setInsumo(insumo);
                movilInsumo.setCantidadActual(stock.getCantidadRecomendada());
                movilInsumoRepository.save(movilInsumo);
            }
        }
    }

    @Transactional(readOnly = true)
    public List<InsumoStockDTO> obtenerInventarioDeMovil(Long movilId, TipoMovil tipoMovil) {
        List<StockEstandarMovil> estandaresActivos = stockEstandarMovilRepository
                .findByTipoMovilAndArchivadoFalseAndInsumo_ActivoTrue(tipoMovil);
        Set<Long> idsArchivados = stockEstandarMovilRepository
                .findByTipoMovilAndArchivadoTrueAndInsumo_ActivoTrue(tipoMovil)
                .stream()
                .filter(stock -> stock.getInsumo() != null)
                .map(stock -> stock.getInsumo().getId())
                .collect(java.util.stream.Collectors.toSet());
        Map<Long, Integer> cantidadesRecomendadas = estandaresActivos.stream()
                .filter(stock -> stock.getInsumo() != null)
                .collect(java.util.stream.Collectors.toMap(
                        stock -> stock.getInsumo().getId(),
                        StockEstandarMovil::getCantidadRecomendada,
                        (primera, segunda) -> primera));

        List<InsumoStockDTO> inventario = new ArrayList<>();
        Set<Long> idsPresentes = new HashSet<>();
        movilInsumoRepository.findByMovilIdOrderByInsumoCategoriaAscInsumoNombreAsc(movilId)
                .stream()
                .filter(stock -> stock.getInsumo() != null
                        && stock.getInsumo().isActivo()
                        && !idsArchivados.contains(stock.getInsumo().getId()))
                .forEach(stock -> {
                    Long insumoId = stock.getInsumo().getId();
                    idsPresentes.add(insumoId);
                    inventario.add(mapearStock(stock, cantidadesRecomendadas.get(insumoId)));
                });

        estandaresActivos.stream()
                .filter(stock -> stock.getInsumo() != null
                        && idsPresentes.add(stock.getInsumo().getId()))
                .map(stock -> mapearStock(
                        stock.getInsumo(), 0, stock.getCantidadRecomendada()))
                .forEach(inventario::add);

        inventario.sort(Comparator
                .comparing((InsumoStockDTO item) -> item.getCategoria().ordinal())
                .thenComparing(InsumoStockDTO::getNombre, String.CASE_INSENSITIVE_ORDER));
        return inventario;
    }

    @Transactional(readOnly = true)
    public List<InsumoStockDTO> obtenerInventarioDeMiMovil(Usuario enfermero) {
        Guardia guardia = guardiaRepository.findByEnfermeroUsernameAndEstado(
                        enfermero.getUsername(), GuardiaEstado.ACTIVA)
                .orElseThrow(() -> new RuntimeException(
                        "No tenés una guardia activa, no hay móvil asignado"));
        return obtenerInventarioDeMovil(
                guardia.getMovil().getId(), guardia.getMovil().getTipoMovil());
    }

    @Transactional(readOnly = true)
    public EquipoOperativoMovilDTO obtenerEquiposMedicosDeMiMovil(Usuario enfermero) {
        Movil movil = buscarGuardiaActiva(enfermero).getMovil();
        return equiposOperativosMovilService.obtenerParaMovil(movil);
    }

    @Transactional
    public List<ConsumoInsumoDTO> registrarConsumo(Usuario enfermero, ConsumoBatchDTO dto) {
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new RuntimeException("Debe seleccionar al menos un insumo para registrar el consumo");
        }

        Guardia guardia = buscarGuardiaActiva(enfermero);
        String motivoExcepcion = validarControlOMotivo(
                enfermero, guardia, dto.getMotivoExcepcionControl());
        Movil movil = guardia.getMovil();

        // Se agrupan duplicados para validar el total real solicitado por insumo.
        Map<Long, Integer> cantidadesPorInsumo = new LinkedHashMap<>();
        for (ConsumoItemDTO item : dto.getItems()) {
            if (item == null || item.getInsumoId() == null) {
                throw new RuntimeException("Cada ítem del consumo debe indicar un insumo");
            }
            if (item.getCantidad() == null || item.getCantidad() <= 0) {
                throw new RuntimeException("La cantidad a consumir debe ser mayor a cero");
            }
            cantidadesPorInsumo.merge(item.getInsumoId(), item.getCantidad(), Integer::sum);
        }

        Incidente incidente = dto.getIncidenteId() == null
                ? null
                : incidenteRepository.findById(dto.getIncidenteId())
                .orElseThrow(() -> new RuntimeException(
                        "No se encontró la atención indicada: " + dto.getIncidenteId()));

        // FASE 1: validar todo el lote antes de modificar cualquier stock.
        Map<Long, MovilInsumo> stockValidado = new LinkedHashMap<>();
        Map<Long, Insumo> insumosValidados = new LinkedHashMap<>();
        List<MovilInsumo> stockDelMovil = movilInsumoRepository
                .findByMovilIdOrderByInsumoCategoriaAscInsumoNombreAsc(movil.getId());

        for (Map.Entry<Long, Integer> entry : cantidadesPorInsumo.entrySet()) {
            Long insumoId = entry.getKey();
            Integer cantidadSolicitada = entry.getValue();
            Insumo insumo = insumoRepository.findById(insumoId)
                    .orElseThrow(() -> new RuntimeException(
                            "No existe el insumo con id: " + insumoId));

            if (insumo.getTipo() == TipoInsumo.REUTILIZABLE) {
                throw new RuntimeException("No se puede registrar consumo de un insumo reutilizable: "
                        + insumo.getNombre());
            }

            MovilInsumo movilInsumo = stockDelMovil.stream()
                    .filter(stock -> stock.getInsumo().getId().equals(insumoId))
                    .findFirst()
                    .orElseThrow(() -> new RuntimeException("El insumo " + insumo.getNombre()
                            + " no forma parte del stock de este móvil"));

            if (movilInsumo.getCantidadActual() < cantidadSolicitada) {
                throw new RuntimeException("Stock insuficiente de " + insumo.getNombre()
                        + ": disponible " + movilInsumo.getCantidadActual()
                        + ", solicitado " + cantidadSolicitada);
            }

            stockValidado.put(insumoId, movilInsumo);
            insumosValidados.put(insumoId, insumo);
        }

        // FASE 2: como todo el lote es válido, se descuenta y se registra junto.
        String loteId = UUID.randomUUID().toString();
        LocalDateTime fechaConsumo = LocalDateTime.now();
        List<ConsumoInsumoDTO> consumos = cantidadesPorInsumo.entrySet().stream().map(entry -> {
            Long insumoId = entry.getKey();
            Integer cantidad = entry.getValue();
            MovilInsumo movilInsumo = stockValidado.get(insumoId);
            movilInsumo.setCantidadActual(movilInsumo.getCantidadActual() - cantidad);
            movilInsumoRepository.save(movilInsumo);

            ConsumoInsumo consumo = new ConsumoInsumo();
            consumo.setMovil(movil);
            consumo.setInsumo(insumosValidados.get(insumoId));
            consumo.setCantidad(cantidad);
            consumo.setObservaciones(dto.getObservaciones() == null
                    ? null : dto.getObservaciones().trim());
            consumo.setEnfermero(enfermero);
            consumo.setIncidente(incidente);
            consumo.setLoteId(loteId);
            consumo.setFecha(fechaConsumo);
            if (motivoExcepcion != null) {
                consumo.setMotivoExcepcionControl(motivoExcepcion);
                consumo.setUsuarioExcepcionControl(enfermero);
                consumo.setFechaExcepcionControl(fechaConsumo);
            }
            return mapearConsumo(consumoInsumoRepository.save(consumo));
        }).toList();

        return consumos;
    }

    @Transactional(readOnly = true)
    public List<ConsumoInsumoDTO> obtenerHistorialDeMovil(Long movilId) {
        return consumoInsumoRepository.findByMovilIdOrderByFechaDesc(movilId)
                .stream()
                .map(this::mapearConsumo)
                .toList();
    }

    @Transactional(readOnly = true)
    /** Historial de uso del enfermero: solo los consumos que registró él, en cualquier móvil. */
    public List<ConsumoInsumoDTO> obtenerHistorialDeMiMovil(Usuario enfermero) {
        return consumoInsumoRepository.findByEnfermeroIdOrderByFechaDesc(enfermero.getId())
                .stream()
                .map(this::mapearConsumo)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SugerenciaReposicionDTO> sugerirReposicionParaMiMovil(Usuario enfermero) {
        Movil movil = buscarGuardiaActiva(enfermero).getMovil();
        Map<Long, MovilInsumo> stockActual = movilInsumoRepository
                .findByMovilIdOrderByInsumoCategoriaAscInsumoNombreAsc(movil.getId())
                .stream()
                .filter(stock -> stock.getInsumo() != null && stock.getInsumo().isActivo())
                .collect(java.util.stream.Collectors.toMap(
                        stock -> stock.getInsumo().getId(), stock -> stock));

        return stockEstandarMovilRepository.findByTipoMovilAndArchivadoFalseAndInsumo_ActivoTrue(movil.getTipoMovil()).stream()
                .filter(stock -> stock.getInsumo() != null)
                .map(stockEstandar -> crearSugerencia(stockEstandar, stockActual))
                .filter(sugerencia -> sugerencia.getCantidadSugerida() > 0)
                .toList();
    }

    @Transactional
    public SolicitudReposicionDTO crearSolicitudReposicion(Usuario enfermero, ReposicionCreateDTO dto) {
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new RuntimeException("Debe seleccionar al menos un insumo para solicitar reposición");
        }

        Guardia guardia = buscarGuardiaActiva(enfermero);
        String motivoExcepcion = validarControlOMotivo(
                enfermero, guardia, dto.getMotivoExcepcionControl());
        Movil movil = guardia.getMovil();
        Map<Long, Integer> cantidades = new LinkedHashMap<>();
        Map<Long, String> motivosCambio = new LinkedHashMap<>();
        Map<Long, String> detallesCambio = new LinkedHashMap<>();
        Set<Long> insumosUnicos = new java.util.HashSet<>();
        Set<String> motivosCambioPermitidos = Set.of("ROTURA", "FALTANTE", "FALLA", "DESGASTE", "OTRO");
        for (ReposicionItemDTO item : dto.getItems()) {
            if (item == null || item.getInsumoId() == null) {
                throw new RuntimeException("Cada ítem de reposición debe indicar un insumo");
            }
            if (!insumosUnicos.add(item.getInsumoId())) {
                throw new RuntimeException("La solicitud contiene un insumo repetido con id: " + item.getInsumoId());
            }
            if (item.getCantidad() == null || item.getCantidad() <= 0) {
                throw new RuntimeException("La cantidad solicitada debe ser mayor a cero");
            }
            Insumo insumo = insumoRepository.findById(item.getInsumoId())
                    .orElseThrow(() -> new RuntimeException("No existe el insumo con id: " + item.getInsumoId()));
            String motivoCambio = item.getMotivoCambio() == null ? null : item.getMotivoCambio().trim().toUpperCase();
            String detalleCambio = item.getDetalleCambio() == null ? null : item.getDetalleCambio().trim();

            if (insumo.getTipo() == TipoInsumo.REUTILIZABLE) {
                if (motivoCambio == null || !motivosCambioPermitidos.contains(motivoCambio)) {
                    throw new RuntimeException("Seleccioná un motivo de cambio para " + insumo.getNombre());
                }
                if (item.getCantidad() != 1) {
                    throw new RuntimeException("El cambio de equipo se solicita de a una unidad: " + insumo.getNombre());
                }
                if ("OTRO".equals(motivoCambio) && (detalleCambio == null || detalleCambio.isBlank())) {
                    throw new RuntimeException("Describí el motivo de cambio para " + insumo.getNombre());
                }
                if (detalleCambio != null && detalleCambio.length() > 500) {
                    throw new RuntimeException("El detalle del cambio de " + insumo.getNombre() + " no puede superar 500 caracteres");
                }
                motivosCambio.put(item.getInsumoId(), motivoCambio);
                detallesCambio.put(item.getInsumoId(), detalleCambio);
            } else if (motivoCambio != null || detalleCambio != null) {
                throw new RuntimeException("El motivo de cambio solo corresponde a equipos reutilizables: " + insumo.getNombre());
            }
            cantidades.merge(item.getInsumoId(), item.getCantidad(), Integer::sum);
        }

        Map<Long, StockEstandarMovil> estandaresPorInsumo = stockEstandarMovilRepository
                .findByTipoMovilAndArchivadoFalseAndInsumo_ActivoTrue(movil.getTipoMovil()).stream()
                .filter(stock -> stock.getInsumo() != null)
                .collect(java.util.stream.Collectors.toMap(
                stock -> stock.getInsumo().getId(), stock -> stock,
                        (primera, segunda) -> primera));
        for (Map.Entry<Long, Integer> entry : cantidades.entrySet()) {
            StockEstandarMovil estandar = estandaresPorInsumo.get(entry.getKey());
            if (estandar == null) {
            String nombre = insumoRepository.findById(entry.getKey())
                .map(Insumo::getNombre)
                .orElse("con id " + entry.getKey());
            throw new RuntimeException("El insumo " + nombre
                        + " no forma parte del estándar de este móvil");
            }
            Integer recomendada = estandar.getCantidadRecomendada();
            if (entry.getValue() > recomendada) {
            throw new RuntimeException("La cantidad solicitada para " + estandar.getInsumo().getNombre()
                        + " no puede superar la cantidad recomendada de " + recomendada);
            }
        }

        Map<Long, MovilInsumo> stockActual = movilInsumoRepository
                .findByMovilIdOrderByInsumoCategoriaAscInsumoNombreAsc(movil.getId())
                .stream()
                .filter(stock -> stock.getInsumo() != null && stock.getInsumo().isActivo())
                .collect(java.util.stream.Collectors.toMap(
                        stock -> stock.getInsumo().getId(), stock -> stock));

        SolicitudReposicion solicitud = new SolicitudReposicion();
        solicitud.setMovil(movil);
        solicitud.setGuardia(guardia);
        solicitud.setEnfermero(enfermero);
        solicitud.setEstado(EstadoReposicion.PENDIENTE);
        solicitud.setPrioridad(dto.getPrioridad() == null ? PrioridadReposicion.NORMAL : dto.getPrioridad());
        solicitud.setEsInterna(false);
        solicitud.setObservaciones(dto.getObservaciones());
        if (motivoExcepcion != null) {
            solicitud.setMotivoExcepcionControl(motivoExcepcion);
            solicitud.setUsuarioExcepcionControl(enfermero);
            solicitud.setFechaExcepcionControl(LocalDateTime.now());
        }
        SolicitudReposicion solicitudGuardada = solicitudReposicionRepository.save(solicitud);

        for (Map.Entry<Long, Integer> entry : cantidades.entrySet()) {
            Insumo insumo = insumoRepository.findById(entry.getKey())
                    .orElseThrow(() -> new RuntimeException(
                            "No existe el insumo con id: " + entry.getKey()));
            MovilInsumo stock = stockActual.get(entry.getKey());

            SolicitudReposicionItem item = new SolicitudReposicionItem();
            item.setSolicitud(solicitudGuardada);
            item.setInsumo(insumo);
            item.setCantidadSolicitada(entry.getValue());
            item.setCantidadActualAlMomento(stock == null ? 0 : stock.getCantidadActual());
            item.setCantidadEntregada(0);
            item.setMotivoCambio(motivosCambio.get(entry.getKey()));
            item.setDetalleCambio(detallesCambio.get(entry.getKey()));
            solicitudReposicionItemRepository.save(item);
        }

        notificacionService.notificarNuevaSolicitud(solicitudGuardada);
        return mapearSolicitud(solicitudGuardada);
    }

    @Transactional(readOnly = true)
    public List<SolicitudReposicionDTO> listarMisSolicitudes(Usuario enfermero) {
        return mapearSolicitudes(solicitudReposicionRepository
                .findByEnfermeroUsernameAndEsInternaFalseOrderByFechaDesc(enfermero.getUsername()));
    }

    /** Solicitudes del enfermero en su sección Reposiciones: activas o archivadas por él. */
    @Transactional(readOnly = true)
    public List<SolicitudReposicionDTO> listarMisSolicitudes(Usuario enfermero, boolean archivadas) {
        return mapearSolicitudes(solicitudReposicionRepository
                .findByEnfermeroUsernameAndEsInternaFalseAndArchivadoEnfermeroOrderByFechaDesc(
                        enfermero.getUsername(), archivadas));
    }

    /** El enfermero archiva o desarchiva una solicitud propia ya resuelta. */
    @Transactional
    public SolicitudReposicionDTO cambiarArchivoMiSolicitud(Long solicitudId, Usuario enfermero, boolean archivar) {
        SolicitudReposicion solicitud = solicitudReposicionRepository
                .findByIdAndEnfermeroUsername(solicitudId, enfermero.getUsername())
                .filter(row -> !row.isEsInterna())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró una solicitud propia"));
        if (archivar && solicitud.getEstado() == EstadoReposicion.PENDIENTE) {
            throw new ResourceConflictException(
                    "Solo podés archivar solicitudes resueltas (completadas, parciales, rechazadas o canceladas)");
        }
        solicitud.setArchivadoEnfermero(archivar);
        return mapearSolicitud(solicitudReposicionRepository.save(solicitud));
    }

    @Transactional(readOnly = true)
    public SolicitudReposicionDTO obtenerMiSolicitud(Long solicitudId, Usuario enfermero) {
        SolicitudReposicion solicitud = solicitudReposicionRepository
                .findByIdAndEnfermeroUsername(solicitudId, enfermero.getUsername())
                .filter(solicitudPropia -> !solicitudPropia.isEsInterna())
                .orElseThrow(() -> new RuntimeException("No se encontró una solicitud propia"));
        return mapearSolicitud(solicitud);
    }

    @Transactional(readOnly = true)
    public List<SolicitudReposicionDTO> listarHistorialArchivado(Usuario coordinador) {
        exigirGuardiaCentralActivaSiCoordinador(coordinador);
        return mapearSolicitudes(solicitudReposicionRepository.findByEsInternaFalseAndArchivadoTrueOrderByFechaDesc());
    }

    @Transactional
    public void desarchivarSolicitudReposicion(Long solicitudId, Usuario coordinador) {
        if (coordinador == null || coordinador.getRol() != Rol.JEF) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "No tenés permiso para desarchivar solicitudes de reposición");
        }
        exigirGuardiaCentralActivaSiCoordinador(coordinador);
        SolicitudReposicion solicitud = solicitudReposicionRepository.findByIdForUpdate(solicitudId)
                .filter(row -> !row.isEsInterna())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la solicitud"));
        if (!solicitud.isArchivado()) return;

        solicitud.setArchivado(false);
        solicitudReposicionRepository.save(solicitud);
        guardarGestion(solicitud, coordinador, "DESARCHIVAR",
                "Solicitud restaurada al historial habitual. Estado conservado: " + solicitud.getEstado(), null);
    }

    @Transactional(readOnly = true)
    public List<SolicitudReposicionDTO> listarSolicitudesPendientes(Usuario solicitante) {
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        return mapearSolicitudes(solicitudReposicionRepository
                .findByEstadoInAndEsInternaFalseAndArchivadoFalseOrderByFechaDesc(
                List.of(EstadoReposicion.PENDIENTE)));
    }

    @Transactional(readOnly = true)
    public List<SolicitudReposicionDTO> listarHistorialSolicitudesReposicion(Usuario solicitante) {
        exigirGuardiaCentralActivaSiCoordinador(solicitante);
        return mapearSolicitudes(
                solicitudReposicionRepository.findByEsInternaFalseAndArchivadoFalseOrderByFechaDesc());
    }

    @Transactional
    public void archivarSolicitudReposicion(Long solicitudId, Usuario coordinador) {
        if (coordinador == null || coordinador.getRol() != Rol.JEF) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "No tenés permiso para archivar solicitudes de reposición");
        }
        exigirGuardiaCentralActivaSiCoordinador(coordinador);
        SolicitudReposicion solicitud = solicitudReposicionRepository.findByIdForUpdate(solicitudId)
                .filter(row -> !row.isEsInterna())
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la solicitud"));
        if (solicitud.isArchivado()) return;

        solicitud.setArchivado(true);
        solicitudReposicionRepository.save(solicitud);
        guardarGestion(solicitud, coordinador, "ARCHIVAR",
                "Solicitud archivada del historial habitual. Estado conservado: " + solicitud.getEstado(), null);
    }

    @Transactional(readOnly = true)
    public List<InsumoStockDTO> catalogoEdicionSolicitudReposicion(Long solicitudId, Usuario coordinador) {
        exigirGuardiaCentralActivaSiCoordinador(coordinador);
        SolicitudReposicion solicitud = solicitudReposicionRepository.findById(solicitudId)
                .filter(row -> !row.isEsInterna())
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la solicitud"));
        Map<Long, MovilInsumo> saldos = movilInsumoRepository
                .findByMovilIdOrderByInsumoCategoriaAscInsumoNombreAsc(solicitud.getMovil().getId())
                .stream()
                .collect(java.util.stream.Collectors.toMap(
                        stock -> stock.getInsumo().getId(), stock -> stock, (primera, segunda) -> primera));
        return stockEstandarMovilRepository.findByTipoMovilAndArchivadoFalseAndInsumo_ActivoTrue(solicitud.getMovil().getTipoMovil()).stream()
                .filter(stock -> stock.getInsumo() != null)
                .map(stock -> {
                    Insumo insumo = stock.getInsumo();
                    InsumoStockDTO dto = new InsumoStockDTO();
                    dto.setInsumoId(insumo.getId());
                    dto.setNombre(insumo.getNombre());
                    dto.setCategoria(insumo.getCategoria());
                    dto.setTipo(insumo.getTipo());
                    dto.setUnidadMedida(insumo.getUnidadMedida());
                    MovilInsumo saldo = saldos.get(insumo.getId());
                    dto.setCantidadActual(saldo == null ? 0 : saldo.getCantidadActual());
                    dto.setCantidadRecomendada(stock.getCantidadRecomendada());
                    return dto;
                })
                .toList();
    }

    @Transactional
    public SolicitudReposicionDTO modificarSolicitudReposicion(
            Long solicitudId, ReposicionCreateDTO dto, Usuario coordinador) {
        exigirGuardiaCentralActivaSiCoordinador(coordinador);
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new IllegalArgumentException("La solicitud debe conservar al menos un elemento");
        }

        SolicitudReposicion solicitud = solicitudReposicionRepository.findByIdForUpdate(solicitudId)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró la solicitud"));
        if (solicitud.isEsInterna()) {
            throw new IllegalArgumentException("Esta pantalla solo permite modificar solicitudes de móviles");
        }
        validarSolicitudAbierta(solicitud);
        if (solicitud.getMovil() == null) {
            throw new IllegalArgumentException("La solicitud no tiene un móvil asociado");
        }

        List<SolicitudReposicionItem> existentes =
                solicitudReposicionItemRepository.findBySolicitudId(solicitudId);
        String valoresAnteriores = snapshotSolicitud(solicitud, existentes);
        Map<Long, StockEstandarMovil> estandar = stockEstandarMovilRepository
                .findByTipoMovilAndArchivadoFalseAndInsumo_ActivoTrue(solicitud.getMovil().getTipoMovil()).stream()
                .filter(row -> row.getInsumo() != null)
                .collect(java.util.stream.Collectors.toMap(
                        row -> row.getInsumo().getId(), row -> row, (primera, segunda) -> primera));
        Map<Long, ReposicionItemDTO> solicitados = new LinkedHashMap<>();
        Set<String> motivosPermitidos = Set.of("ROTURA", "FALTANTE", "FALLA", "DESGASTE", "OTRO");

        for (ReposicionItemDTO itemDto : dto.getItems()) {
            if (itemDto == null || itemDto.getInsumoId() == null
                    || itemDto.getCantidad() == null || itemDto.getCantidad() <= 0) {
                throw new IllegalArgumentException("Cada elemento debe tener una cantidad mayor a cero");
            }
            if (solicitados.putIfAbsent(itemDto.getInsumoId(), itemDto) != null) {
                throw new IllegalArgumentException("No repitas un elemento en la solicitud");
            }
            StockEstandarMovil standard = estandar.get(itemDto.getInsumoId());
            if (standard == null) {
                throw new IllegalArgumentException("El elemento no forma parte del estándar de este móvil");
            }
            Insumo insumo = standard.getInsumo();
            if (itemDto.getCantidad() > standard.getCantidadRecomendada()) {
                throw new IllegalArgumentException("La cantidad solicitada para " + insumo.getNombre()
                        + " supera el estándar (" + standard.getCantidadRecomendada() + ")");
            }
            if (insumo.getTipo() == TipoInsumo.REUTILIZABLE) {
                String motivo = itemDto.getMotivoCambio() == null
                        ? null : itemDto.getMotivoCambio().trim().toUpperCase();
                String detalle = itemDto.getDetalleCambio() == null
                        ? null : itemDto.getDetalleCambio().trim();
                if (itemDto.getCantidad() != 1 || motivo == null || !motivosPermitidos.contains(motivo)) {
                    throw new IllegalArgumentException("Cada equipo reutilizable requiere cantidad uno y motivo válido");
                }
                if ("OTRO".equals(motivo) && (detalle == null || detalle.isBlank())) {
                    throw new IllegalArgumentException("Describí el motivo de cambio para " + insumo.getNombre());
                }
                if (detalle != null && detalle.length() > 500) {
                    throw new IllegalArgumentException("El detalle del cambio no puede superar 500 caracteres");
                }
                itemDto.setMotivoCambio(motivo);
                itemDto.setDetalleCambio(detalle);
            } else if (itemDto.getMotivoCambio() != null || itemDto.getDetalleCambio() != null) {
                throw new IllegalArgumentException("El motivo solo corresponde a equipos reutilizables");
            }
        }

        for (SolicitudReposicionItem item : existentes) {
            ReposicionItemDTO pedido = solicitados.get(item.getInsumo().getId());
            if (pedido == null) {
                if (item.getCantidadEntregada() > 0) {
                    throw new IllegalArgumentException("No se puede quitar un insumo que ya tuvo entregas");
                }
                solicitudReposicionItemRepository.delete(item);
                continue;
            }
            int entregado = item.getCantidadEntregada() == null ? 0 : item.getCantidadEntregada();
            if (pedido.getCantidad() < entregado) {
                throw new IllegalArgumentException("La cantidad solicitada no puede ser menor a lo ya entregado");
            }
            item.setCantidadSolicitada(pedido.getCantidad());
            item.setMotivoCambio(pedido.getMotivoCambio());
            item.setDetalleCambio(pedido.getDetalleCambio());
            solicitudReposicionItemRepository.save(item);
            solicitados.remove(item.getInsumo().getId());
        }

        Map<Long, MovilInsumo> stockActual = movilInsumoRepository
                .findByMovilIdOrderByInsumoCategoriaAscInsumoNombreAsc(solicitud.getMovil().getId())
                .stream()
                .collect(java.util.stream.Collectors.toMap(
                        stock -> stock.getInsumo().getId(), stock -> stock, (primera, segunda) -> primera));
        for (ReposicionItemDTO nuevoPedido : solicitados.values()) {
            Insumo insumo = estandar.get(nuevoPedido.getInsumoId()).getInsumo();
            SolicitudReposicionItem nuevo = new SolicitudReposicionItem();
            nuevo.setSolicitud(solicitud);
            nuevo.setInsumo(insumo);
            nuevo.setCantidadSolicitada(nuevoPedido.getCantidad());
            nuevo.setCantidadEntregada(0);
            MovilInsumo saldo = stockActual.get(insumo.getId());
            nuevo.setCantidadActualAlMomento(saldo == null ? 0 : saldo.getCantidadActual());
            nuevo.setMotivoCambio(nuevoPedido.getMotivoCambio());
            nuevo.setDetalleCambio(nuevoPedido.getDetalleCambio());
            solicitudReposicionItemRepository.save(nuevo);
        }

        solicitud.setObservaciones(dto.getObservaciones());
        List<SolicitudReposicionItem> actuales =
                solicitudReposicionItemRepository.findBySolicitudId(solicitudId);
        actualizarEstadoSolicitud(solicitud, actuales);
        solicitud.setUsuarioUltimaGestion(coordinador);
        solicitud.setFechaUltimaGestion(LocalDateTime.now());
        solicitudReposicionRepository.save(solicitud);
        guardarGestion(solicitud, coordinador, "MODIFICACION",
                "Valores anteriores:\n" + valoresAnteriores
                        + "\nValores nuevos:\n" + snapshotSolicitud(solicitud, actuales),
                "Modificación de solicitud");
        return mapearSolicitud(solicitud);
    }

    @Transactional
    public SolicitudReposicionDTO entregarSolicitudReposicion(Long solicitudId,
                                                              ReposicionEntregaDTO dto,
                                                              Usuario coordinador) {
        exigirGuardiaCentralActivaSiCoordinador(coordinador);
        if (dto == null || dto.getItems() == null || dto.getItems().isEmpty()) {
            throw new RuntimeException("Indicá al menos un ítem y una cantidad para entregar");
        }
        if (dto.getObservaciones() != null && dto.getObservaciones().trim().length() > 500) {
            throw new IllegalArgumentException("Las observaciones de la entrega no pueden superar 500 caracteres");
        }
        SolicitudReposicion solicitud = solicitudReposicionRepository.findByIdForUpdate(solicitudId)
                .orElseThrow(() -> new RuntimeException("No se encontró la solicitud " + solicitudId));
        validarSolicitudAbierta(solicitud);
        if (solicitud.isEsInterna()) {
            throw new IllegalArgumentException("La solicitud interna no puede procesarse como reposición de móvil");
        }

        Map<Long, SolicitudReposicionItem> itemsSolicitud = solicitudReposicionItemRepository
                .findBySolicitudId(solicitudId).stream()
                .collect(java.util.stream.Collectors.toMap(SolicitudReposicionItem::getId, item -> item));
        Map<Long, Integer> cantidades = new LinkedHashMap<>();
        for (com.sigem.backend.dto.ReposicionEntregaItemDTO entrega : dto.getItems()) {
            if (entrega == null || entrega.getItemId() == null || entrega.getCantidad() == null
                    || entrega.getCantidad() <= 0) {
                throw new RuntimeException("Cada entrega debe indicar un ítem y una cantidad mayor a cero");
            }
            if (cantidades.putIfAbsent(entrega.getItemId(), entrega.getCantidad()) != null) {
                throw new RuntimeException("La entrega contiene un ítem repetido");
            }
            SolicitudReposicionItem item = itemsSolicitud.get(entrega.getItemId());
            if (item == null) {
                throw new RuntimeException("El ítem " + entrega.getItemId() + " no pertenece a esta solicitud");
            }
            if (item.getInsumo().getTipo() == TipoInsumo.REUTILIZABLE) {
                throw new IllegalArgumentException(
                        "Los cambios de equipos reutilizables se gestionan desde Equipos Médicos y no generan movimientos de stock");
            }
            int pendiente = item.getCantidadSolicitada() - item.getCantidadEntregada();
            if (entrega.getCantidad() > pendiente) {
                throw new RuntimeException("La entrega de " + item.getInsumo().getNombre()
                        + " supera lo pendiente (" + pendiente + ")");
            }
        }

        Map<Long, StockDepositoCentral> stockValidado = new LinkedHashMap<>();
        Map<Long, MovilInsumo> stockMovilValidado = new LinkedHashMap<>();
        for (Long itemId : cantidades.keySet().stream().sorted().toList()) {
            SolicitudReposicionItem item = itemsSolicitud.get(itemId);
            StockDepositoCentral stock = stockDepositoCentralRepository
                    .findActiveByInsumoIdForUpdate(item.getInsumo().getId())
                    .orElseThrow(() -> new RuntimeException("No hay stock central activo de "
                            + item.getInsumo().getNombre()));
            if (stock.getCantidadActual() < cantidades.get(itemId)) {
                throw new RuntimeException("Stock central insuficiente de " + item.getInsumo().getNombre()
                        + ": disponible " + stock.getCantidadActual()
                        + ", solicitado " + cantidades.get(itemId));
            }
            stockValidado.put(itemId, stock);

            MovilInsumo stockMovil = movilInsumoRepository
                    .findByMovilIdAndInsumoIdForUpdate(
                            solicitud.getMovil().getId(), item.getInsumo().getId())
                    .orElseGet(() -> {
                        MovilInsumo nuevo = new MovilInsumo();
                        nuevo.setMovil(solicitud.getMovil());
                        nuevo.setInsumo(item.getInsumo());
                        nuevo.setCantidadActual(0);
                        return nuevo;
                    });
            stockMovilValidado.put(itemId, stockMovil);
        }

        for (Map.Entry<Long, Integer> entrega : cantidades.entrySet()) {
            SolicitudReposicionItem item = itemsSolicitud.get(entrega.getKey());
            StockDepositoCentral stock = stockValidado.get(entrega.getKey());
            MovilInsumo stockMovil = stockMovilValidado.get(entrega.getKey());
            int cantidadEntregada = entrega.getValue();

            int anterior = stock.getCantidadActual();
            int nuevo = anterior - cantidadEntregada;
            stock.setCantidadActual(nuevo);
            stockDepositoCentralRepository.save(stock);
            stockMovil.setCantidadActual(stockMovil.getCantidadActual() + cantidadEntregada);
            movilInsumoRepository.save(stockMovil);
            item.setCantidadEntregada(item.getCantidadEntregada() + cantidadEntregada);
            solicitudReposicionItemRepository.save(item);

            MovimientoDepositoCentral movimiento = new MovimientoDepositoCentral();
            movimiento.setStock(stock);
            movimiento.setUsuario(coordinador);
            movimiento.setSolicitud(solicitud);
            movimiento.setTipo(TipoMovimientoDeposito.ENTREGA_REPOSICION);
            movimiento.setCantidad(cantidadEntregada);
            movimiento.setCantidadAnterior(anterior);
            movimiento.setCantidadNueva(nuevo);
                String detalleCambio = item.getMotivoCambio() == null ? ""
                    : " · cambio " + item.getMotivoCambio()
                    + (item.getDetalleCambio() == null ? "" : ": " + item.getDetalleCambio());
                    String motivoMovimiento = "Entrega de " + item.getInsumo().getNombre()
                        + " para solicitud #" + solicitudId + detalleCambio;
                    movimiento.setMotivo(motivoMovimiento.substring(0, Math.min(500, motivoMovimiento.length())));
            movimientoDepositoCentralRepository.save(movimiento);
        }

        actualizarEstadoSolicitud(solicitud, itemsSolicitud.values().stream().toList());
        solicitud.setUsuarioUltimaGestion(coordinador);
        solicitud.setFechaUltimaGestion(LocalDateTime.now());
        SolicitudReposicion guardada = solicitudReposicionRepository.save(solicitud);
        String resumenEntrega = cantidades.entrySet().stream()
                .map(entrega -> itemsSolicitud.get(entrega.getKey()).getInsumo().getNombre()
                        + ": " + entrega.getValue())
                .collect(java.util.stream.Collectors.joining("; "));
        guardarGestion(guardada, coordinador, "ENTREGA", resumenEntrega,
                dto.getObservaciones() == null ? null : dto.getObservaciones().trim());
        notificacionService.crearNotificacionReposicion(
                guardada, guardada.getEstado() != EstadoReposicion.COMPLETADA);
        return mapearSolicitud(guardada);
    }

    @Transactional
    public SolicitudReposicionDTO rechazarSolicitudReposicion(Long solicitudId, String motivo, Usuario coordinador) {
        exigirGuardiaCentralActivaSiCoordinador(coordinador);
        if (motivo == null || motivo.isBlank()) {
            throw new RuntimeException("El motivo del rechazo es obligatorio");
        }
        if (motivo.trim().length() > 500) {
            throw new RuntimeException("El motivo no puede superar 500 caracteres");
        }
        SolicitudReposicion solicitud = solicitudReposicionRepository.findByIdForUpdate(solicitudId)
                .orElseThrow(() -> new RuntimeException("No se encontró la solicitud " + solicitudId));
        validarSolicitudAbierta(solicitud);
        solicitud.setEstado(EstadoReposicion.RECHAZADA);
        solicitud.setMotivoResolucion(motivo.trim());
        solicitud.setUsuarioUltimaGestion(coordinador);
        solicitud.setFechaUltimaGestion(LocalDateTime.now());
        SolicitudReposicion guardada = solicitudReposicionRepository.save(solicitud);
        guardarGestion(guardada, coordinador, "RECHAZO", "Solicitud rechazada",
                motivo.trim());
        // El pedido de un móvil lo hizo un enfermero: tiene que saber que no se lo van a entregar
        if (guardada.getEnfermero() != null) {
            notificacionService.crearNotificacionRechazoReposicion(guardada, motivo.trim());
        }
        return mapearSolicitud(guardada);
    }

    // Solo PENDIENTE está abierta: una entrega PARCIAL cierra la solicitud con lo entregado.
    private void validarSolicitudAbierta(SolicitudReposicion solicitud) {
        if (solicitud.getEstado() != EstadoReposicion.PENDIENTE) {
            throw new ResourceConflictException("La solicitud ya fue "
                    + (solicitud.getEstado() == EstadoReposicion.PARCIAL ? "repuesta parcialmente y quedó cerrada" : "cerrada")
                    + ": lo que faltó se pide en una nueva solicitud");
        }
    }

    private void exigirGuardiaCentralActivaSiCoordinador(Usuario usuario) {
        if (usuario != null && usuario.getRol() == Rol.JEF) {
            guardiaRepository.findByEnfermeroUsernameAndEstadoAndTipoGuardia(
                            usuario.getUsername(), GuardiaEstado.ACTIVA,
                            com.sigem.backend.model.TipoGuardia.CENTRAL)
                    .orElseThrow(() -> new RuntimeException(
                            "Iniciá tu guardia en la central de operaciones para gestionar estas solicitudes"));
        }
    }

    @Transactional(readOnly = true)
    public EstadoControlGuardiaDTO obtenerEstadoControlGuardia(Usuario enfermero) {
        EstadoControlGuardiaDTO dto = new EstadoControlGuardiaDTO();
        guardiaRepository.findByEnfermeroUsernameAndEstado(
                        enfermero.getUsername(), GuardiaEstado.ACTIVA)
                .ifPresent(guardia -> {
                    dto.setGuardiaActiva(true);
                    dto.setMovilNumeroInterno(guardia.getMovil().getNumeroInterno());
                    dto.setMovilEtiqueta(guardia.getMovil().etiqueta());
                    dto.setControlCompletado(controlMovilRepository.existsByGuardia_IdAndEnfermero_Id(
                            guardia.getId(), enfermero.getId()));
                    boolean excepcion = guardia.getMotivoExcepcionControl() != null
                            && !guardia.getMotivoExcepcionControl().isBlank();
                    dto.setExcepcionActiva(excepcion && !dto.isControlCompletado());
                    dto.setMotivoExcepcion(dto.isExcepcionActiva() ? guardia.getMotivoExcepcionControl() : null);
                    dto.setExcepcionEnUso(dto.isExcepcionActiva() && guardia.getIncidenteExcepcionId() != null);
                });
        return dto;
    }

    /**
     * Guarda en la guardia activa una excepción al control del móvil: habilita aceptar el incidente
     * en curso (y registrar uso o reposición) sin el control. Se limpia al finalizar la atención.
     */
    @Transactional
    public EstadoControlGuardiaDTO registrarExcepcionControl(Usuario enfermero, String motivo) {
        Guardia guardia = guardiaRepository.findByEnfermeroUsernameAndEstado(enfermero.getUsername(), GuardiaEstado.ACTIVA)
                .filter(g -> g.getTipoGuardia() == com.sigem.backend.model.TipoGuardia.MOVIL)
                .orElseThrow(() -> new ResourceConflictException("Necesitás una guardia activa en un móvil para registrar la excepción"));
        if (controlMovilRepository.existsByGuardia_IdAndEnfermero_Id(guardia.getId(), enfermero.getId())) {
            throw new ResourceConflictException("El control del móvil ya está completo: no hace falta una excepción");
        }
        String motivoNormalizado = motivo == null ? "" : motivo.trim();
        if (motivoNormalizado.isEmpty()) {
            throw new IllegalArgumentException("Indicá el motivo de la excepción");
        }
        guardia.setMotivoExcepcionControl(motivoNormalizado);
        guardia.setFechaExcepcionControl(LocalDateTime.now());
        guardiaRepository.save(guardia);
        return obtenerEstadoControlGuardia(enfermero);
    }

    private String validarControlOMotivo(Usuario enfermero, Guardia guardia, String motivo) {
        boolean controlCompletado = controlMovilRepository.existsByGuardia_IdAndEnfermero_Id(
                guardia.getId(), enfermero.getId());
        if (controlCompletado) {
            return null;
        }
        // Sin motivo propio vale la excepción guardada en la guardia
        if ((motivo == null || motivo.isBlank()) && guardia.getMotivoExcepcionControl() != null
                && !guardia.getMotivoExcepcionControl().isBlank()) {
            return guardia.getMotivoExcepcionControl();
        }
        if (motivo == null || motivo.isBlank()) {
            throw new RuntimeException(
                    "Debés completar el control del móvil de la guardia activa o indicar un motivo de excepción");
        }
        String motivoNormalizado = motivo.trim();
        if (motivoNormalizado.length() > 500) {
            throw new RuntimeException("El motivo de excepción no puede superar 500 caracteres");
        }
        return motivoNormalizado;
    }

    private void exigirPermisoReposicionInterna(Usuario usuario) {
        if (usuario == null || (usuario.getRol() != Rol.JEF && usuario.getRol() != Rol.ADM)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "No tenés permiso para gestionar solicitudes internas");
        }
    }

    private SugerenciaReposicionDTO crearSugerencia(StockEstandarMovil estandar,
                                                     Map<Long, MovilInsumo> stockActual) {
        Insumo insumo = estandar.getInsumo();
        MovilInsumo actual = stockActual.get(insumo.getId());
        int cantidadActual = actual == null ? 0 : actual.getCantidadActual();
        SugerenciaReposicionDTO dto = new SugerenciaReposicionDTO();
        dto.setInsumoId(insumo.getId());
        dto.setNombre(insumo.getNombre());
        dto.setCategoria(insumo.getCategoria());
        dto.setCantidadActual(cantidadActual);
        dto.setCantidadRecomendada(estandar.getCantidadRecomendada());
        dto.setCantidadSugerida(estandar.getCantidadRecomendada() - cantidadActual);
        return dto;
    }

    private SolicitudReposicionDTO mapearSolicitud(SolicitudReposicion solicitud) {
        return mapearSolicitud(solicitud, null);
    }

    private List<SolicitudReposicionDTO> mapearSolicitudes(List<SolicitudReposicion> solicitudes) {
        if (solicitudes.isEmpty()) {
            return List.of();
        }

        SolicitudReposicionMappingData datos = new SolicitudReposicionMappingData();
        List<Long> solicitudIds = solicitudes.stream().map(SolicitudReposicion::getId).toList();
        movimientoDepositoCentralRepository.findBySolicitudIdInOrderByFechaAsc(solicitudIds)
                .forEach(movimiento -> datos.movimientos
                        .computeIfAbsent(movimiento.getSolicitud().getId(), ignored -> new ArrayList<>())
                        .add(movimiento));
        solicitudReposicionGestionRepository.findBySolicitudIdInOrderByFechaAsc(solicitudIds)
                .forEach(gestion -> datos.gestiones
                        .computeIfAbsent(gestion.getSolicitud().getId(), ignored -> new ArrayList<>())
                        .add(gestion));
        solicitudReposicionItemRepository.findBySolicitudIdIn(solicitudIds)
                .forEach(item -> datos.items
                        .computeIfAbsent(item.getSolicitud().getId(), ignored -> new ArrayList<>())
                        .add(item));

        List<Long> movilIds = solicitudes.stream()
                .map(SolicitudReposicion::getMovil)
                .filter(java.util.Objects::nonNull)
                .map(Movil::getId)
                .distinct()
                .toList();
        if (!movilIds.isEmpty()) {
            movilInsumoRepository.findByMovilIdInOrderByInsumoCategoriaAscInsumoNombreAsc(movilIds)
                    .forEach(stock -> datos.stockMovil
                            .computeIfAbsent(stock.getMovil().getId(), ignored -> new LinkedHashMap<>())
                            .putIfAbsent(stock.getInsumo().getId(), stock.getCantidadActual()));
        }

        List<Long> guardiaIds = solicitudes.stream()
                .map(SolicitudReposicion::getGuardia)
                .filter(java.util.Objects::nonNull)
                .map(Guardia::getId)
                .distinct()
                .toList();
        if (!guardiaIds.isEmpty()) {
            controlMovilRepository.findByGuardia_IdInOrderByFechaDesc(guardiaIds)
                    .forEach(control -> datos.controlesPorGuardia.putIfAbsent(
                            control.getGuardia().getId(), control));
        }
        List<Long> controlIds = datos.controlesPorGuardia.values().stream()
                .map(ControlMovil::getId)
                .toList();
        if (!controlIds.isEmpty()) {
            controlMovilItemRepository.findByControlIdIn(controlIds)
                    .forEach(item -> datos.controlItems.putIfAbsent(
                            new ControlItemKey(item.getControl().getId(), item.getInsumo().getId()), item));
        }

        return solicitudes.stream().map(solicitud -> mapearSolicitud(solicitud, datos)).toList();
    }

    private SolicitudReposicionDTO mapearSolicitud(
            SolicitudReposicion solicitud, SolicitudReposicionMappingData datos) {
        SolicitudReposicionDTO dto = new SolicitudReposicionDTO();
        dto.setId(solicitud.getId());
        dto.setMovilNumeroInterno(solicitud.getMovil() == null
                ? null : solicitud.getMovil().getNumeroInterno());
        dto.setMovilEtiqueta(Movil.etiquetaDe(solicitud.getMovil()));
        if (solicitud.getGuardia() != null) {
            dto.setGuardiaId(solicitud.getGuardia().getId());
            dto.setGuardiaTurno(solicitud.getGuardia().getTurno());
            dto.setGuardiaFechaInicio(solicitud.getGuardia().getFechaInicio());
        }
        dto.setEnfermeroNombre(nombreCompleto(solicitud.getEnfermero()));
        dto.setSolicitanteId(solicitud.getEnfermero().getId());
        dto.setSolicitanteNombre(nombreCompleto(solicitud.getEnfermero()));
        dto.setFecha(solicitud.getFecha());
        dto.setFechaEmision(solicitud.getFecha());
        dto.setFechaEmisionEpochMillis(solicitud.getFecha()
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli());
        dto.setEstado(solicitud.getEstado());
        dto.setPrioridad(solicitud.getPrioridad());
        dto.setInterna(solicitud.isEsInterna());
        dto.setArchivado(solicitud.isArchivado());
        dto.setArchivadoEnfermero(solicitud.isArchivadoEnfermero());
        dto.setObservaciones(solicitud.getObservaciones());
        dto.setMotivoResolucion(solicitud.getMotivoResolucion());
        if (solicitud.getUsuarioUltimaGestion() != null) {
            dto.setUsuarioUltimaGestion(solicitud.getUsuarioUltimaGestion().getNombre() + " "
                + solicitud.getUsuarioUltimaGestion().getApellido());
        }
        dto.setFechaUltimaGestion(solicitud.getFechaUltimaGestion());
        dto.setMotivoExcepcionControl(solicitud.getMotivoExcepcionControl());
        if (solicitud.getUsuarioExcepcionControl() != null) {
            dto.setUsuarioExcepcionControl(nombreCompleto(solicitud.getUsuarioExcepcionControl()));
        }
        dto.setFechaExcepcionControl(solicitud.getFechaExcepcionControl());
        List<MovimientoDepositoCentral> movimientosSolicitud = (datos == null
                ? movimientoDepositoCentralRepository.findBySolicitudIdOrderByFechaAsc(solicitud.getId())
                : datos.movimientos.getOrDefault(solicitud.getId(), List.of())).stream()
                .filter(movimiento -> movimiento.getTipo() == TipoMovimientoDeposito.ENTREGA_REPOSICION)
                .toList();
        List<ReposicionEntregaHistorialDTO> entregas = movimientosSolicitud.stream()
                .map(this::mapearEntrega)
                .toList();
        dto.setEntregas(entregas);
        List<SolicitudReposicionGestion> gestionesRegistradas = datos == null
                ? solicitudReposicionGestionRepository.findBySolicitudIdOrderByFechaAsc(solicitud.getId())
                : datos.gestiones.getOrDefault(solicitud.getId(), List.of());
        List<SolicitudReposicionGestionDTO> gestiones = gestionesRegistradas.stream()
                .map(this::mapearGestion)
                .toList();
        dto.setGestiones(gestiones);
        Map<Long, String> coordinadores = new LinkedHashMap<>();
        movimientosSolicitud.forEach(movimiento -> {
            Usuario participante = movimiento.getUsuario();
            coordinadores.putIfAbsent(participante.getId(), nombreCompleto(participante)
                    + " (" + participante.getUsername() + ")");
        });
        gestionesRegistradas.forEach(gestion -> {
            Usuario participante = gestion.getCoordinador();
            coordinadores.putIfAbsent(participante.getId(), nombreCompleto(participante)
                    + " (" + participante.getUsername() + ")");
        });
        if (solicitud.getUsuarioUltimaGestion() != null) {
            Usuario participante = solicitud.getUsuarioUltimaGestion();
            coordinadores.putIfAbsent(participante.getId(), nombreCompleto(participante)
                    + " (" + participante.getUsername() + ")");
        }
        dto.setCoordinadoresPrepararon(List.copyOf(coordinadores.values()));
        List<SolicitudReposicionItem> items = datos == null
                ? solicitudReposicionItemRepository.findBySolicitudId(solicitud.getId())
                : datos.items.getOrDefault(solicitud.getId(), List.of());
        Map<Long, Integer> stockMovilActual = solicitud.getMovil() == null
                ? Map.of()
                : datos == null
                        ? movilInsumoRepository.findByMovilIdOrderByInsumoCategoriaAscInsumoNombreAsc(
                                        solicitud.getMovil().getId()).stream()
                                .collect(java.util.stream.Collectors.toMap(
                                        stock -> stock.getInsumo().getId(), MovilInsumo::getCantidadActual,
                                        (primero, segundo) -> primero))
                        : datos.stockMovil.getOrDefault(solicitud.getMovil().getId(), Map.of());
        dto.setItems(items.stream()
                .map(item -> mapearItemReposicion(item, solicitud.getGuardia(),
                        stockMovilActual.getOrDefault(item.getInsumo().getId(), 0), datos))
                .toList());
        return dto;
    }

    private String nombreCompleto(Usuario usuario) {
        return usuario.getNombre() + " " + usuario.getApellido();
    }

    private ItemReposicionDTO mapearItemReposicion(
            SolicitudReposicionItem item, Guardia guardia, Integer cantidadActualMovil,
            SolicitudReposicionMappingData datos) {
        ItemReposicionDTO dto = new ItemReposicionDTO();
        dto.setId(item.getId());
        dto.setInsumoId(item.getInsumo().getId());
        dto.setInsumoNombre(item.getInsumo().getNombre());
        dto.setCategoria(item.getInsumo().getCategoria());
        dto.setTipo(item.getInsumo().getTipo());
        dto.setCantidadSolicitada(item.getCantidadSolicitada());
        dto.setCantidadEntregada(item.getCantidadEntregada());
        dto.setCantidadActualAlMomento(item.getCantidadActualAlMomento());
        dto.setCantidadActualMovil(cantidadActualMovil);
        dto.setMotivoCambio(item.getMotivoCambio());
        dto.setDetalleCambio(item.getDetalleCambio());
        if (guardia != null) {
            ControlMovil control = datos == null
                    ? controlMovilRepository.findFirstByGuardia_IdOrderByFechaDesc(guardia.getId()).orElse(null)
                    : datos.controlesPorGuardia.get(guardia.getId());
            ControlMovilItem controlItem = control == null ? null : datos == null
                    ? controlMovilItemRepository.findFirstByControlIdAndInsumoId(
                            control.getId(), item.getInsumo().getId()).orElse(null)
                    : datos.controlItems.get(new ControlItemKey(control.getId(), item.getInsumo().getId()));
            if (controlItem != null) {
                dto.setControlFecha(control.getFecha());
                dto.setControlResultado(control.getResultado() == null
                        ? null : control.getResultado().name());
                dto.setControlNumeroSerie(controlItem.getNumeroSerieSnapshot() != null
                        ? controlItem.getNumeroSerieSnapshot() : controlItem.getNumeroSerie());
                dto.setControlObservacion(controlItem.getObservacion());
                dto.setControlFaltante(controlItem.getEstadoEquipo()
                        == com.sigem.backend.model.EstadoEquipo.FALTANTE);
                dto.setControlNoCoincide(controlItem.isEquipoNoCoincide());
                dto.setControlEquipoObservado(controlItem.getEquipoObservado());
            }
        }
        return dto;
    }

    private SolicitudReposicionGestionDTO mapearGestion(SolicitudReposicionGestion gestion) {
        SolicitudReposicionGestionDTO dto = new SolicitudReposicionGestionDTO();
        dto.setFecha(gestion.getFecha());
        dto.setCoordinador(nombreCompleto(gestion.getCoordinador()));
        dto.setCoordinadorUsername(gestion.getCoordinador().getUsername());
        dto.setAccion(gestion.getAccion());
        dto.setDetalle(gestion.getDetalle());
        dto.setObservaciones(gestion.getObservaciones());
        return dto;
    }

    private String snapshotSolicitud(SolicitudReposicion solicitud, List<SolicitudReposicionItem> items) {
        String lineas = items.stream()
                .map(item -> item.getInsumo().getNombre()
                        + " [solicitado=" + item.getCantidadSolicitada()
                        + ", entregado=" + item.getCantidadEntregada()
                        + ", motivo=" + (item.getMotivoCambio() == null ? "-" : item.getMotivoCambio())
                        + ", detalle=" + (item.getDetalleCambio() == null ? "-" : item.getDetalleCambio()) + "]")
                .collect(java.util.stream.Collectors.joining("; "));
        return "Observaciones: " + (solicitud.getObservaciones() == null ? "-" : solicitud.getObservaciones())
                + "\nElementos: " + lineas;
    }

    private void guardarGestion(SolicitudReposicion solicitud, Usuario coordinador,
                                String accion, String detalle, String observaciones) {
        SolicitudReposicionGestion gestion = new SolicitudReposicionGestion();
        gestion.setSolicitud(solicitud);
        gestion.setCoordinador(coordinador);
        gestion.setAccion(accion);
        gestion.setDetalle(detalle == null ? "" : detalle);
        gestion.setObservaciones(observaciones);
        solicitudReposicionGestionRepository.save(gestion);
    }

    private void actualizarEstadoSolicitud(
            SolicitudReposicion solicitud, List<SolicitudReposicionItem> items) {
        List<SolicitudReposicionItem> insumos = items.stream()
                .filter(item -> item.getInsumo().getTipo() != TipoInsumo.REUTILIZABLE)
                .toList();
        if (insumos.isEmpty()) {
            solicitud.setEstado(EstadoReposicion.PENDIENTE);
            return;
        }
        boolean completa = insumos.stream().allMatch(item ->
                item.getCantidadEntregada() >= item.getCantidadSolicitada());
        boolean hayEntrega = insumos.stream().anyMatch(item -> item.getCantidadEntregada() > 0);
        solicitud.setEstado(completa ? EstadoReposicion.COMPLETADA
                : hayEntrega ? EstadoReposicion.PARCIAL : EstadoReposicion.PENDIENTE);
    }

    private Guardia buscarGuardiaActiva(Usuario enfermero) {
        return guardiaRepository.findByEnfermeroUsernameAndEstado(
                        enfermero.getUsername(), GuardiaEstado.ACTIVA)
                .orElseThrow(() -> new RuntimeException(
                        "No tenés una guardia activa, no hay móvil asignado"));
    }

    private ConsumoInsumoDTO mapearConsumo(ConsumoInsumo consumo) {
        ConsumoInsumoDTO dto = new ConsumoInsumoDTO();
        dto.setId(consumo.getId());
        dto.setInsumoNombre(consumo.getInsumo().getNombre());
        dto.setCategoria(consumo.getInsumo().getCategoria());
        dto.setCantidad(consumo.getCantidad());
        dto.setEnfermeroNombre(consumo.getEnfermero().getNombre() + " "
                + consumo.getEnfermero().getApellido());
        if (consumo.getIncidente() != null) {
            dto.setIncidenteId(consumo.getIncidente().getId());
            dto.setIncidenteUbicacion(consumo.getIncidente().getUbicacion());
        }
        dto.setLoteId(consumo.getLoteId());
        dto.setFecha(consumo.getFecha());
        dto.setObservaciones(consumo.getObservaciones());
        dto.setMovilNumeroInterno(consumo.getMovil().getNumeroInterno());
        dto.setMovilEtiqueta(consumo.getMovil().etiqueta());
        if (consumo.getIncidente() != null) {
            dto.setNumeroIncidente(consumo.getIncidente().getNumeroIncidente());
        }
        dto.setMotivoExcepcionControl(consumo.getMotivoExcepcionControl());
        if (consumo.getUsuarioExcepcionControl() != null) {
            dto.setUsuarioExcepcionControl(nombreCompleto(consumo.getUsuarioExcepcionControl()));
        }
        dto.setFechaExcepcionControl(consumo.getFechaExcepcionControl());
        return dto;
    }

    private ReposicionEntregaHistorialDTO mapearEntrega(MovimientoDepositoCentral movimiento) {
        ReposicionEntregaHistorialDTO dto = new ReposicionEntregaHistorialDTO();
        dto.setFecha(movimiento.getFecha());
        dto.setInsumoNombre(movimiento.getStock().getInsumo().getNombre());
        dto.setCantidad(movimiento.getCantidad());
        dto.setDetalle(movimiento.getMotivo());
        dto.setUsuario(nombreCompleto(movimiento.getUsuario()));
        dto.setUsuarioUsername(movimiento.getUsuario().getUsername());
        return dto;
    }

    private static class SolicitudReposicionMappingData {
        private final Map<Long, List<MovimientoDepositoCentral>> movimientos = new HashMap<>();
        private final Map<Long, List<SolicitudReposicionGestion>> gestiones = new HashMap<>();
        private final Map<Long, List<SolicitudReposicionItem>> items = new HashMap<>();
        private final Map<Long, Map<Long, Integer>> stockMovil = new HashMap<>();
        private final Map<Long, ControlMovil> controlesPorGuardia = new HashMap<>();
        private final Map<ControlItemKey, ControlMovilItem> controlItems = new HashMap<>();
    }

    private record ControlItemKey(Long controlId, Long insumoId) {}

    private InsumoStockDTO mapearStock(MovilInsumo movilInsumo, Integer cantidadRecomendada) {
        return mapearStock(movilInsumo.getInsumo(),
                movilInsumo.getCantidadActual(), cantidadRecomendada);
    }

    private InsumoStockDTO mapearStock(Insumo insumo, Integer cantidadActual, Integer cantidadRecomendada) {
        InsumoStockDTO dto = new InsumoStockDTO();
        dto.setInsumoId(insumo.getId());
        dto.setNombre(insumo.getNombre());
        dto.setCategoria(insumo.getCategoria());
        dto.setTipo(insumo.getTipo());
        dto.setUnidadMedida(insumo.getUnidadMedida());
        dto.setCantidadActual(cantidadActual);
        dto.setCantidadRecomendada(cantidadRecomendada);
        return dto;
    }
}