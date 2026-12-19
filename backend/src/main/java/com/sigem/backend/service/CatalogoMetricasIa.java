package com.sigem.backend.service;

import com.sigem.backend.config.RelojConfig;
import com.sigem.backend.dto.ConsultaMetricaDTO;
import com.sigem.backend.dto.SeccionInformeDTO;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.BiFunction;

/**
 * Catálogo cerrado de métricas que puede pedir el Asistente IA (HT-01). La IA no consulta la base: elige
 * una métrica, cómo agruparla y qué filtrar, y este catálogo valida el pedido y calcula los números
 * reutilizando los servicios del Tablero. Solo devuelve agregados: nunca texto libre ni datos de pacientes.
 * Del personal, solo nombre y apellido en la métrica de horas de guardia (decisión del 19/12/2026). En las
 * métricas de incidentes muestra los grupos de 1 o 2 casos como "menos de 3".
 */
@Component
public class CatalogoMetricasIa {

    public static final String MENOS_DE_3 = "menos de 3";
    static final int MAX_DIAS_PERIODO = 366;
    static final int DIAS_POR_DEFECTO = 30;

    private static final DateTimeFormatter DD_MM_YYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MM_YYYY = DateTimeFormatter.ofPattern("MM/yyyy");

    // ─── Dimensiones ─────────────────────────────────────────────────────

    /** Un valor de una dimensión: {@code orden} para ordenar, {@code codigo} para filtrar, {@code etiqueta} para mostrar. */
    record Valor(String orden, String codigo, String etiqueta) {}

    /** Un hecho a contar: sus valores por dimensión y cuántos casos representa. */
    record Hecho(Map<String, Valor> valores, long cantidad) {}

    /** Período ya resuelto (días en hora de Argentina, ambos inclusive); null en las métricas de estado actual. */
    public record Periodo(LocalDate desde, LocalDate hasta) {}

    private static final Map<String, String> NOMBRE_DIMENSION = mapa(
            "dia", "Día",
            "semana", "Semana",
            "mes", "Mes",
            "prioridad", "Prioridad",
            "estado", "Estado",
            "tipo_equipo", "Tipo de equipo",
            "categoria", "Categoría",
            "situacion_stock", "Situación de stock",
            "tipo_solicitud", "Tipo de pedido",
            "movil", "Móvil",
            "insumo", "Insumo",
            "persona", "Persona",
            "tipo_guardia", "Tipo de guardia",
            "rol", "Rol");

    /** Cuántas filas muestran las métricas de ranking; el resto se suma en "Otros (n)". */
    static final int FILAS_RANKING = 10;
    static final int MAX_FILAS_RANKING = 50;

    static final Map<String, String> ETIQUETA_PRIORIDAD = mapa(
            "ALTA", "Alta", "MEDIA", "Media", "BAJA", "Baja");
    static final Map<String, String> ETIQUETA_ESTADO_INCIDENTE = mapa(
            "PENDIENTE", "Pendiente", "PENDIENTE_REASIGNACION", "Pendiente de reasignación", "EN_PROCESO", "En proceso",
            "RECHAZADO", "Rechazado", "FINALIZADO", "Finalizado", "CANCELADO", "Cancelado");
    static final Map<String, String> ETIQUETA_ESTADO_MOVIL = mapa(
            "OPERATIVO", "Operativo", "EN_SERVICIO", "En servicio", "EN_TRASLADO", "En traslado",
            "EN_MANTENIMIENTO", "En mantenimiento", "FUERA_DE_SERVICIO", "Fuera de servicio");
    static final Map<String, String> ETIQUETA_ESTADO_EQUIPO = mapa(
            "OPERATIVO", "Operativo (en un móvil)", "DISPONIBLE", "Disponible", "MANTENIMIENTO", "Mantenimiento",
            "AVERIADO", "Averiado", "BAJA", "Baja");
    static final Map<String, String> ETIQUETA_TIPO_EQUIPO = mapa(
            "ELECTROCARDIOGRAFO", "Electrocardiógrafo", "CARDIODESFIBRILADOR", "Cardiodesfibrilador",
            "RESPIRADOR", "Respirador");
    static final Map<String, String> ETIQUETA_CATEGORIA_INSUMO = mapa(
            "MEDICACION", "Medicación", "DESCARTABLE", "Descartable", "TRAUMA", "Trauma", "VIA_AEREA", "Vía aérea",
            "EQUIPO_MEDICO", "Equipo médico", "OXIGENO", "Oxígeno", "ANTISEPTICO", "Antiséptico", "KIT", "Kit",
            "MONITOREO", "Monitoreo", "CURACION", "Curación", "SOLUCION", "Solución");
    static final Map<String, String> ETIQUETA_SITUACION_STOCK = mapa(
            "SIN_STOCK", "Sin stock", "BAJO_MINIMO", "Bajo mínimo", "SUFICIENTE", "Stock suficiente");
    static final Map<String, String> ETIQUETA_ESTADO_REPOSICION = mapa(
            "PENDIENTE", "Pendiente", "EN_PROCESO", "En proceso", "PARCIAL", "Parcial", "COMPLETADA", "Completada",
            "RECHAZADA", "Rechazada", "CANCELADA", "Cancelada");
    static final Map<String, String> ETIQUETA_ROL_PERSONAL = mapa(
            "ENF", "Enfermería", "JEF", "Jefatura de enfermería", "DES", "Despacho",
            "ADM", "Administración", "DIR", "Dirección");
    static final Map<String, String> ETIQUETA_TIPO_GUARDIA = mapa(
            "MOVIL", "Guardia de móvil", "CENTRAL", "Guardia central");
    static final Map<String, String> ETIQUETA_TIPO_SOLICITUD = mapa(
            "MOVIL", "Pedido de móvil", "INTERNA", "Solicitud interna");

    // ─── Métricas ────────────────────────────────────────────────────────

    /**
     * Una métrica del catálogo. {@code principales}: dimensiones posibles para las filas (la primera es la
     * de por defecto); {@code desgloses}: dimensiones posibles para las columnas; {@code filtros}: valores
     * admitidos (códigos, en orden) por cada dimensión filtrable. Sin período = estado actual.
     */
    public record DefinicionMetrica(String id, String nombre, String descripcion, List<String> principales,
                                    List<String> desgloses, Map<String, Map<String, String>> filtros,
                                    boolean usaPeriodo, BiFunction<CatalogoMetricasIa, Periodo, List<Hecho>> hechos,
                                    String unidad, boolean protegeGruposChicos, boolean ranking) {

        DefinicionMetrica(String id, String nombre, String descripcion, List<String> principales,
                          List<String> desgloses, Map<String, Map<String, String>> filtros,
                          boolean usaPeriodo, BiFunction<CatalogoMetricasIa, Periodo, List<Hecho>> hechos) {
            this(id, nombre, descripcion, principales, desgloses, filtros, usaPeriodo, hechos, "Cantidad", false, false);
        }

        DefinicionMetrica conUnidad(String otraUnidad) {
            return new DefinicionMetrica(id, nombre, descripcion, principales, desgloses, filtros, usaPeriodo, hechos,
                    otraUnidad, protegeGruposChicos, ranking);
        }

        /** Métricas de incidentes: detrás de cada caso hay un paciente, así que los grupos de 1 o 2 se ocultan. */
        DefinicionMetrica protegida() {
            return new DefinicionMetrica(id, nombre, descripcion, principales, desgloses, filtros, usaPeriodo, hechos,
                    unidad, true, ranking);
        }

        /** Filas ordenadas de mayor a menor, las primeras {@link #FILAS_RANKING} y el resto en "Otros (n)". */
        DefinicionMetrica enRanking() {
            return new DefinicionMetrica(id, nombre, descripcion, principales, desgloses, filtros, usaPeriodo, hechos,
                    unidad, protegeGruposChicos, true);
        }
    }

    private static final List<DefinicionMetrica> METRICAS = List.of(
            new DefinicionMetrica("incidentes_por_periodo", "Incidentes por período",
                    "Cantidad de incidentes registrados (por fecha de asignación) agrupados por día, semana o mes. "
                            + "Se puede desglosar por prioridad o estado y filtrar por prioridad o estado.",
                    List.of("dia", "semana", "mes"), List.of("prioridad", "estado"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD, "estado", ETIQUETA_ESTADO_INCIDENTE),
                    true, CatalogoMetricasIa::hechosIncidentes).protegida(),
            new DefinicionMetrica("incidentes_por_prioridad", "Incidentes por prioridad",
                    "Cantidad de incidentes del período por prioridad (alta, media, baja). "
                            + "Se puede desglosar por estado o mes y filtrar por estado.",
                    List.of("prioridad"), List.of("estado", "mes"),
                    filtros("estado", ETIQUETA_ESTADO_INCIDENTE, null, null),
                    true, CatalogoMetricasIa::hechosIncidentes).protegida(),
            new DefinicionMetrica("incidentes_por_estado", "Incidentes por estado",
                    "Cantidad de incidentes del período por estado (pendiente, en proceso, finalizado, cancelado, etc.). "
                            + "Se puede desglosar por prioridad o mes y filtrar por prioridad.",
                    List.of("estado"), List.of("prioridad", "mes"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD, null, null),
                    true, CatalogoMetricasIa::hechosIncidentes).protegida(),
            new DefinicionMetrica("flota_por_estado", "Flota por estado",
                    "Cantidad de móviles (ambulancias) por estado en este momento. No depende del período.",
                    List.of("estado"), List.of(), Map.of(),
                    false, (catalogo, periodo) -> catalogo.hechosFlota()),
            new DefinicionMetrica("equipos_medicos_por_estado", "Equipos médicos por estado",
                    "Cantidad de equipos médicos (electrocardiógrafos, cardiodesfibriladores, respiradores) por estado "
                            + "en este momento: operativo en un móvil, disponible, mantenimiento, averiado o baja. "
                            + "Se puede agrupar o desglosar por tipo de equipo y filtrar por tipo o estado. No depende del período.",
                    List.of("estado", "tipo_equipo"), List.of("tipo_equipo", "estado"),
                    filtros("tipo_equipo", ETIQUETA_TIPO_EQUIPO, "estado", ETIQUETA_ESTADO_EQUIPO),
                    false, (catalogo, periodo) -> catalogo.hechosEquipos()),
            new DefinicionMetrica("insumos_por_situacion_stock", "Insumos del depósito por situación de stock",
                    "Cantidad de insumos del depósito central según su stock en este momento: sin stock, bajo mínimo "
                            + "(igual o por debajo del mínimo) o suficiente. Sirve para saber cuántos insumos están bajo "
                            + "mínimo. Se puede agrupar o desglosar por categoría y filtrar por situación o categoría. "
                            + "No depende del período.",
                    List.of("situacion_stock", "categoria"), List.of("categoria", "situacion_stock"),
                    filtros("situacion_stock", ETIQUETA_SITUACION_STOCK, "categoria", ETIQUETA_CATEGORIA_INSUMO),
                    false, (catalogo, periodo) -> catalogo.hechosStock()),
            new DefinicionMetrica("consumo_por_categoria", "Consumo de insumos por categoría",
                    "Unidades de insumos consumidas en los móviles durante el período, por categoría de insumo. "
                            + "Se puede agrupar por mes o semana, desglosar por mes o categoría y filtrar por categoría.",
                    List.of("categoria", "mes", "semana"), List.of("mes", "categoria"),
                    filtros("categoria", ETIQUETA_CATEGORIA_INSUMO, null, null),
                    true, CatalogoMetricasIa::hechosConsumo).conUnidad("Unidades"),
            new DefinicionMetrica("reposiciones_por_estado", "Pedidos de reposición por estado",
                    "Cantidad de pedidos de reposición del período por estado (pendiente, en proceso, parcial, "
                            + "completada, rechazada, cancelada). Incluye pedidos de móviles y solicitudes internas: se puede "
                            + "agrupar o desglosar por tipo de pedido o mes y filtrar por estado o tipo.",
                    List.of("estado", "tipo_solicitud", "mes"), List.of("tipo_solicitud", "mes", "estado"),
                    filtros("estado", ETIQUETA_ESTADO_REPOSICION, "tipo_solicitud", ETIQUETA_TIPO_SOLICITUD),
                    true, CatalogoMetricasIa::hechosReposiciones),
            new DefinicionMetrica("incidentes_por_movil", "Incidentes por móvil",
                    "Ranking de móviles (por número interno) según la cantidad de incidentes del período, de mayor a "
                            + "menor: los " + FILAS_RANKING + " primeros y el resto sumado en \"Otros\". Sirve para saber qué "
                            + "móvil atendió más incidentes. Solo cuenta incidentes con móvil asignado: los cancelados "
                            + "antes de asignar uno no figuran. Se puede desglosar por prioridad, estado o mes y filtrar "
                            + "por prioridad o estado.",
                    List.of("movil"), List.of("prioridad", "estado", "mes"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD, "estado", ETIQUETA_ESTADO_INCIDENTE),
                    true, CatalogoMetricasIa::hechosIncidentesConMovil).protegida().enRanking(),
            new DefinicionMetrica("consumo_por_insumo", "Consumo por insumo",
                    "Ranking de insumos según las unidades consumidas en los móviles durante el período, de mayor a "
                            + "menor: los " + FILAS_RANKING + " primeros y el resto sumado en \"Otros\". Sirve para saber cuál "
                            + "fue el insumo más consumido. Se puede desglosar por mes y filtrar por categoría.",
                    List.of("insumo"), List.of("mes"),
                    filtros("categoria", ETIQUETA_CATEGORIA_INSUMO, null, null),
                    true, CatalogoMetricasIa::hechosConsumo).conUnidad("Unidades").enRanking(),
            new DefinicionMetrica("horas_guardia_por_persona", "Horas de guardia por persona",
                    "Ranking del personal (nombre y apellido) según las horas de guardia finalizadas que empezaron "
                            + "en el período, de mayor a menor: los " + FILAS_RANKING + " primeros y el resto sumado en "
                            + "\"Otros\". Sirve para saber quién hizo más horas de guardia. Horas redondeadas por guardia. "
                            + "Para \"el enfermero con más horas\" filtrá por rol ENF (Enfermería); JEF es Jefatura de "
                            + "enfermería. Se puede desglosar por rol, tipo de guardia (móvil o central) o mes y filtrar "
                            + "por rol o tipo de guardia.",
                    List.of("persona"), List.of("rol", "tipo_guardia", "mes"),
                    filtros("rol", ETIQUETA_ROL_PERSONAL, "tipo_guardia", ETIQUETA_TIPO_GUARDIA),
                    true, CatalogoMetricasIa::hechosGuardias).conUnidad("Horas").enRanking()
    );

    private final IncidenteService incidenteService;
    private final MovilService movilService;
    private final TableroService tableroService;
    private final Clock clock;

    public CatalogoMetricasIa(IncidenteService incidenteService, MovilService movilService,
                              TableroService tableroService, Clock clock) {
        this.incidenteService = incidenteService;
        this.movilService = movilService;
        this.tableroService = tableroService;
        this.clock = clock;
    }

    public List<DefinicionMetrica> metricas() {
        return METRICAS;
    }

    /** Nombre en español de una dimensión (para describir el catálogo). */
    public static String nombreDimension(String dimension) {
        return NOMBRE_DIMENSION.getOrDefault(dimension, dimension);
    }

    // ─── Consulta ────────────────────────────────────────────────────────

    /** Resultado de una consulta: la consulta normalizada (con nombre y período usados) y la tabla. */
    public static class ResultadoMetrica {
        private final ConsultaMetricaDTO consulta;
        private final SeccionInformeDTO tabla;
        private final long totalCasos;

        ResultadoMetrica(ConsultaMetricaDTO consulta, SeccionInformeDTO tabla, long totalCasos) {
            this.consulta = consulta;
            this.tabla = tabla;
            this.totalCasos = totalCasos;
        }

        public ConsultaMetricaDTO getConsulta() { return consulta; }
        public SeccionInformeDTO getTabla() { return tabla; }
        public boolean sinDatos() { return totalCasos == 0; }
    }

    /**
     * Valida la consulta contra el catálogo y la calcula. Sin período se usa el filtro del Tablero
     * ({@code desdePorDefecto}/{@code hastaPorDefecto}) y, si tampoco hay, los últimos 30 días.
     *
     * @throws IllegalArgumentException si la métrica, las dimensiones, los filtros o el período no son válidos
     */
    public ResultadoMetrica consultar(ConsultaMetricaDTO consulta, LocalDate desdePorDefecto, LocalDate hastaPorDefecto) {
        if (consulta == null || consulta.getMetrica() == null) {
            throw new IllegalArgumentException("Falta indicar la métrica");
        }
        DefinicionMetrica metrica = METRICAS.stream()
                .filter(m -> m.id().equals(consulta.getMetrica().trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("La métrica '" + consulta.getMetrica()
                        + "' no está en el catálogo. Métricas disponibles: " + idsDisponibles()));

        List<String> agrupacion = validarAgrupacion(metrica, consulta.getAgruparPor());
        Map<String, String> filtros = validarFiltros(metrica, consulta.getFiltros());
        Periodo periodo = metrica.usaPeriodo()
                ? resolverPeriodo(consulta.getDesde(), consulta.getHasta(), desdePorDefecto, hastaPorDefecto)
                : null;

        boolean menor = validarOrden(metrica, consulta.getOrden());
        int limite = validarLimite(metrica, consulta.getLimite());
        boolean rankea = metrica.ranking() && agrupacion.get(0).equals(metrica.principales().get(0));

        List<Hecho> origen = new ArrayList<>(metrica.hechos().apply(this, periodo));
        if (rankea) origen.addAll(universo(metrica.id()));
        // Un registro en cero (insumo, móvil o persona sin actividad) no tiene fecha, estado ni prioridad:
        // los filtros por esas dimensiones no lo descartan, porque igual tuvo 0 en ellas.
        List<Hecho> hechos = origen.stream()
                .filter(h -> filtros.entrySet().stream().allMatch(f -> {
                    Valor v = h.valores().get(f.getKey());
                    return v == null ? h.cantidad() == 0 : f.getValue().equals(v.codigo());
                }))
                .toList();

        if (rankea) {
            hechos = rankear(hechos, agrupacion.get(0), menor, limite);
        }

        ConsultaMetricaDTO normalizada = new ConsultaMetricaDTO();
        normalizada.setMetrica(metrica.id());
        normalizada.setNombre(metrica.nombre());
        normalizada.setAgruparPor(agrupacion);
        normalizada.setFiltros(filtros);
        normalizada.setDesde(periodo == null ? null : periodo.desde());
        normalizada.setHasta(periodo == null ? null : periodo.hasta());
        if (metrica.ranking()) {
            normalizada.setOrden(menor ? "menor" : "mayor");
            normalizada.setLimite(limite);
        }

        long total = hechos.stream().mapToLong(Hecho::cantidad).sum();
        SeccionInformeDTO tabla = agrupacion.size() == 1
                ? tablaSimple(metrica, agrupacion.get(0), hechos, total)
                : tablaCruzada(metrica, agrupacion.get(0), agrupacion.get(1), hechos, total);
        return new ResultadoMetrica(normalizada, tabla, total);
    }

    private static boolean validarOrden(DefinicionMetrica metrica, String orden) {
        if (orden == null || orden.isBlank()) return false;
        exigirRanking(metrica, "orden");
        String normalizado = orden.trim().toLowerCase(Locale.ROOT);
        if (!normalizado.equals("mayor") && !normalizado.equals("menor")) {
            throw new IllegalArgumentException("El orden debe ser 'mayor' o 'menor'");
        }
        return normalizado.equals("menor");
    }

    private static int validarLimite(DefinicionMetrica metrica, Integer limite) {
        if (limite == null) return FILAS_RANKING;
        exigirRanking(metrica, "límite");
        if (limite < 1 || limite > MAX_FILAS_RANKING) {
            throw new IllegalArgumentException("El límite debe estar entre 1 y " + MAX_FILAS_RANKING + " filas");
        }
        return limite;
    }

    private static void exigirRanking(DefinicionMetrica metrica, String que) {
        if (!metrica.ranking()) {
            throw new IllegalArgumentException("'" + metrica.nombre() + "' no es un ranking: no acepta " + que
                    + ". Los rankings son: " + String.join(", ", METRICAS.stream()
                    .filter(DefinicionMetrica::ranking).map(DefinicionMetrica::id).toList()));
        }
    }

    /** Todos los insumos, móviles o personas posibles, en cero, para que el ranking muestre también a los inactivos. */
    private List<Hecho> universo(String metrica) {
        return switch (metrica) {
            case "consumo_por_insumo" -> tableroService.listarInsumosParaMetricas().stream()
                    .filter(i -> i.insumo() != null && !i.insumo().isBlank())
                    .map(i -> new Hecho(new LinkedHashMap<>(Map.of(
                            "insumo", valorLibre(i.insumo(), null),
                            "categoria", valorDe(i.categoria(), ETIQUETA_CATEGORIA_INSUMO))), 0))
                    .toList();
            case "incidentes_por_movil" -> movilService.listarTodos().stream()
                    .filter(m -> m.getNumeroInterno() != null && !m.getNumeroInterno().isBlank())
                    .map(m -> new Hecho(new LinkedHashMap<>(Map.of("movil", valorLibre(m.getNumeroInterno(), null))), 0))
                    .toList();
            case "horas_guardia_por_persona" -> tableroService.listarPersonalParaMetricas().stream()
                    .filter(p -> p.usuario() != null)
                    .map(p -> new Hecho(new LinkedHashMap<>(Map.of(
                            "persona", new Valor(p.persona(), p.usuario(), p.persona()),
                            "rol", valorDe(p.rol(), ETIQUETA_ROL_PERSONAL))), 0))
                    .toList();
            default -> List.of();
        };
    }

    private static String idsDisponibles() {
        return String.join(", ", METRICAS.stream().map(DefinicionMetrica::id).toList());
    }

    private static List<String> validarAgrupacion(DefinicionMetrica metrica, List<String> pedida) {
        if (pedida == null || pedida.isEmpty()) {
            return List.of(metrica.principales().get(0));
        }
        if (pedida.size() > 2) {
            throw new IllegalArgumentException("Se puede agrupar por hasta 2 dimensiones");
        }
        String principal = normalizarId(pedida.get(0));
        if (!metrica.principales().contains(principal)) {
            throw new IllegalArgumentException("No se puede agrupar '" + metrica.nombre() + "' por '" + pedida.get(0)
                    + "'. Opciones: " + String.join(", ", metrica.principales()));
        }
        if (pedida.size() == 1) {
            return List.of(principal);
        }
        String desglose = normalizarId(pedida.get(1));
        if (!metrica.desgloses().contains(desglose) || desglose.equals(principal)) {
            throw new IllegalArgumentException("No se puede desglosar '" + metrica.nombre() + "' por '" + pedida.get(1)
                    + "'. Opciones: " + (metrica.desgloses().isEmpty() ? "ninguna"
                    : String.join(", ", metrica.desgloses().stream().filter(d -> !d.equals(principal)).toList())));
        }
        return List.of(principal, desglose);
    }

    private static Map<String, String> validarFiltros(DefinicionMetrica metrica, Map<String, String> pedidos) {
        Map<String, String> filtros = new LinkedHashMap<>();
        if (pedidos == null) return filtros;
        for (Map.Entry<String, String> filtro : pedidos.entrySet()) {
            String dimension = normalizarId(filtro.getKey());
            Map<String, String> admitidos = metrica.filtros().get(dimension);
            if (admitidos == null) {
                throw new IllegalArgumentException("No se puede filtrar '" + metrica.nombre() + "' por '" + filtro.getKey()
                        + "'. Filtros: " + (metrica.filtros().isEmpty() ? "ninguno" : String.join(", ", metrica.filtros().keySet())));
            }
            String pedido = sinTildes(filtro.getValue());
            String codigo = admitidos.entrySet().stream()
                    .filter(v -> sinTildes(v.getKey()).equals(pedido) || sinTildes(v.getValue()).equals(pedido))
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Valor de filtro inválido para '" + dimension
                            + "': '" + filtro.getValue() + "'. Valores: " + String.join(", ", admitidos.keySet())));
            filtros.put(dimension, codigo);
        }
        return filtros;
    }

    /**
     * Período que se usa cuando la consulta no trae fechas: el filtro del Tablero tal como se lo
     * describe a la IA. Sin hasta = hoy; sin desde = los últimos 30 días si tampoco hay hasta, o los
     * 366 días previos al hasta. Un filtro más largo que el máximo se recorta a sus últimos 366 días.
     *
     * @throws IllegalArgumentException si el filtro del Tablero tiene desde posterior a hasta
     */
    public Periodo periodoPorDefecto(LocalDate desdeTablero, LocalDate hastaTablero) {
        LocalDate hasta = hastaTablero != null ? hastaTablero : hoy();
        LocalDate desde;
        if (desdeTablero != null) {
            desde = desdeTablero;
        } else if (hastaTablero == null) {
            desde = hasta.minusDays(DIAS_POR_DEFECTO - 1);
        } else {
            desde = hasta.minusDays(MAX_DIAS_PERIODO - 1);
        }
        if (desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 > MAX_DIAS_PERIODO) {
            desde = hasta.minusDays(MAX_DIAS_PERIODO - 1);
        }
        return new Periodo(desde, hasta);
    }

    /** Fechas pedidas por la IA: sin hasta = hoy; sin desde = los 30 días previos al hasta. */
    private Periodo resolverPeriodo(LocalDate desde, LocalDate hasta, LocalDate desdePorDefecto, LocalDate hastaPorDefecto) {
        if (desde == null && hasta == null) {
            return periodoPorDefecto(desdePorDefecto, hastaPorDefecto);
        }
        if (hasta == null) hasta = hoy();
        if (desde == null) desde = hasta.minusDays(DIAS_POR_DEFECTO - 1);
        if (desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 > MAX_DIAS_PERIODO) {
            throw new IllegalArgumentException("El período puede abarcar hasta " + MAX_DIAS_PERIODO + " días");
        }
        return new Periodo(desde, hasta);
    }

    private LocalDate hoy() {
        return LocalDate.now(clock.withZone(RelojConfig.ZONA_NEGOCIO));
    }

    // ─── Tablas ──────────────────────────────────────────────────────────

    private static SeccionInformeDTO tablaSimple(DefinicionMetrica metrica, String dimension, List<Hecho> hechos, long total) {
        Map<Valor, Long> conteo = contar(hechos, dimension);
        List<List<Object>> filas = new ArrayList<>();
        conteo.forEach((valor, cantidad) -> filas.add(List.of(valor.etiqueta(), cifra(metrica, cantidad))));

        SeccionInformeDTO tabla = new SeccionInformeDTO();
        tabla.setTitulo(metrica.nombre());
        tabla.setColumnas(List.of(nombreDimension(dimension), metrica.unidad()));
        tabla.setFilas(filas);
        tabla.setTotales(List.of("Total", cifra(metrica, total)));
        return tabla;
    }

    private static SeccionInformeDTO tablaCruzada(DefinicionMetrica metrica, String filasDim, String columnasDim,
                                                  List<Hecho> hechos, long total) {
        List<Valor> columnas = new ArrayList<>(contar(hechos, columnasDim).keySet());
        Map<Valor, List<Hecho>> porFila = new TreeMap<>(Comparator.comparing(Valor::orden));
        hechos.forEach(h -> porFila.computeIfAbsent(h.valores().get(filasDim), k -> new ArrayList<>()).add(h));

        List<List<Object>> filas = new ArrayList<>();
        porFila.forEach((valorFila, hechosFila) -> {
            Map<Valor, Long> conteo = contar(hechosFila, columnasDim);
            List<Object> fila = new ArrayList<>();
            fila.add(valorFila.etiqueta());
            columnas.forEach(c -> fila.add(cifra(metrica, conteo.getOrDefault(c, 0L))));
            fila.add(cifra(metrica, hechosFila.stream().mapToLong(Hecho::cantidad).sum()));
            filas.add(fila);
        });

        Map<Valor, Long> totalesColumna = contar(hechos, columnasDim);
        List<Object> totales = new ArrayList<>();
        totales.add("Total");
        columnas.forEach(c -> totales.add(cifra(metrica, totalesColumna.get(c))));
        totales.add(cifra(metrica, total));

        List<String> encabezados = new ArrayList<>();
        encabezados.add(nombreDimension(filasDim));
        columnas.forEach(c -> encabezados.add(c.etiqueta()));
        encabezados.add("Total");

        SeccionInformeDTO tabla = new SeccionInformeDTO();
        tabla.setTitulo(metrica.nombre() + ", por " + nombreDimension(filasDim).toLowerCase(Locale.ROOT)
                + " y " + nombreDimension(columnasDim).toLowerCase(Locale.ROOT));
        tabla.setColumnas(encabezados);
        tabla.setFilas(filas);
        tabla.setTotales(totales);
        return tabla;
    }

    private static Map<Valor, Long> contar(List<Hecho> hechos, String dimension) {
        Map<Valor, Long> conteo = new TreeMap<>(Comparator.comparing(Valor::orden));
        hechos.forEach(h -> {
            Valor v = h.valores().get(dimension);
            if (v != null) conteo.merge(v, h.cantidad(), Long::sum);
        });
        return conteo;
    }

    /** Los grupos de 1 o 2 casos se muestran como "menos de 3", para que nadie sea identificable. */
    private static Object cifra(DefinicionMetrica metrica, long cantidad) {
        return metrica.protegeGruposChicos() ? protegido(cantidad) : cantidad;
    }

    /**
     * Ordena los valores de {@code dimension} por cantidad (de mayor a menor, o de menor a mayor) y junta
     * los que pasan de {@code limite} en una sola fila "Otros (n)". Los totales no cambian.
     */
    private static List<Hecho> rankear(List<Hecho> hechos, String dimension, boolean menor, int limite) {
        Map<String, Long> porCodigo = new LinkedHashMap<>();
        Map<String, Valor> valores = new LinkedHashMap<>();
        hechos.forEach(h -> {
            Valor v = h.valores().get(dimension);
            porCodigo.merge(v.codigo(), h.cantidad(), Long::sum);
            valores.putIfAbsent(v.codigo(), v);
        });
        List<String> orden = porCodigo.keySet().stream()
                .sorted(Comparator.comparing((String c) -> menor ? porCodigo.get(c) : -porCodigo.get(c))
                        .thenComparing(c -> valores.get(c).etiqueta(), String.CASE_INSENSITIVE_ORDER))
                .toList();
        int resto = Math.max(orden.size() - limite, 0);
        Valor otros = new Valor("~~", "OTROS", "Otros (" + resto + ")");
        Map<String, Valor> nuevos = new LinkedHashMap<>();
        for (int i = 0; i < orden.size(); i++) {
            Valor v = valores.get(orden.get(i));
            nuevos.put(orden.get(i), i < limite ? new Valor(String.format("%04d", i), v.codigo(), v.etiqueta()) : otros);
        }
        return hechos.stream().map(h -> {
            Map<String, Valor> copia = new LinkedHashMap<>(h.valores());
            copia.put(dimension, nuevos.get(h.valores().get(dimension).codigo()));
            return new Hecho(copia, h.cantidad());
        }).toList();
    }

    static Object protegido(long cantidad) {
        return cantidad > 0 && cantidad < 3 ? MENOS_DE_3 : cantidad;
    }

    // ─── Fuentes de datos (solo agregados) ───────────────────────────────

    private List<Hecho> hechosIncidentes(Periodo periodo) {
        return incidenteService.listarParaMetricas(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(i -> i.fecha() != null)
                .map(i -> {
                    Map<String, Valor> valores = valoresDeFecha(i.fecha());
                    valores.put("prioridad", valorDe(i.prioridad() == null ? null : i.prioridad().name(), ETIQUETA_PRIORIDAD));
                    valores.put("estado", valorDe(i.estado() == null ? null : i.estado().name(), ETIQUETA_ESTADO_INCIDENTE));
                    if (i.movil() != null && !i.movil().isBlank()) valores.put("movil", valorLibre(i.movil(), null));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    /** Solo los incidentes que tuvieron un móvil: un cancelado antes de asignar no lo atendió ningún móvil. */
    private List<Hecho> hechosIncidentesConMovil(Periodo periodo) {
        return hechosIncidentes(periodo).stream().filter(h -> h.valores().containsKey("movil")).toList();
    }

    /** Día, semana y mes (en hora de Argentina) de una fecha guardada en UTC. */
    private static Map<String, Valor> valoresDeFecha(LocalDateTime fechaUtc) {
        LocalDate dia = fechaUtc.atOffset(ZoneOffset.UTC).atZoneSameInstant(RelojConfig.ZONA_NEGOCIO).toLocalDate();
        LocalDate lunes = dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Map<String, Valor> valores = new LinkedHashMap<>();
        valores.put("dia", new Valor(dia.toString(), dia.toString(), dia.format(DD_MM_YYYY)));
        valores.put("semana", new Valor(lunes.toString(), lunes.toString(), "Semana del " + lunes.format(DD_MM_YYYY)));
        valores.put("mes", new Valor(dia.withDayOfMonth(1).toString(), dia.withDayOfMonth(1).toString(), dia.format(MM_YYYY)));
        return valores;
    }

    private static LocalDateTime inicioUtc(Periodo periodo) {
        return TableroService.inicioUtc(periodo.desde());
    }

    private static LocalDateTime finExclusivoUtc(Periodo periodo) {
        return TableroService.inicioUtc(periodo.hasta().plusDays(1));
    }

    private List<Hecho> hechosStock() {
        return tableroService.listarStockParaMetricas().stream()
                .map(s -> new Hecho(Map.of(
                        "situacion_stock", valorDe(s.situacion(), ETIQUETA_SITUACION_STOCK),
                        "categoria", valorDe(s.categoria(), ETIQUETA_CATEGORIA_INSUMO)), 1))
                .toList();
    }

    private List<Hecho> hechosConsumo(Periodo periodo) {
        return tableroService.listarConsumosParaMetricas(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(c -> c.fecha() != null && c.unidades() > 0)
                .map(c -> {
                    Map<String, Valor> valores = valoresDeFecha(c.fecha());
                    valores.put("categoria", valorDe(c.categoria(), ETIQUETA_CATEGORIA_INSUMO));
                    valores.put("insumo", valorLibre(c.insumo(), "Sin dato"));
                    return new Hecho(valores, c.unidades());
                })
                .toList();
    }

    private List<Hecho> hechosGuardias(Periodo periodo) {
        return tableroService.listarGuardiasParaMetricas(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(g -> g.inicio() != null && g.horas() > 0)
                .map(g -> {
                    Map<String, Valor> valores = valoresDeFecha(g.inicio());
                    // El código (usuario) solo agrupa; a la IA le llega la etiqueta: nombre y apellido.
                    valores.put("persona", g.usuario() == null ? new Valor("~", "SIN_DATO", "Sin dato")
                            : new Valor(g.persona(), g.usuario(), g.persona()));
                    valores.put("tipo_guardia", valorDe(g.tipo(), ETIQUETA_TIPO_GUARDIA));
                    valores.put("rol", valorDe(g.rol(), ETIQUETA_ROL_PERSONAL));
                    return new Hecho(valores, g.horas());
                })
                .toList();
    }

    private List<Hecho> hechosReposiciones(Periodo periodo) {
        return tableroService.listarReposicionesParaMetricas(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(r -> r.fecha() != null)
                .map(r -> {
                    Map<String, Valor> valores = valoresDeFecha(r.fecha());
                    valores.put("estado", valorDe(r.estado(), ETIQUETA_ESTADO_REPOSICION));
                    valores.put("tipo_solicitud", valorDe(r.interna() ? "INTERNA" : "MOVIL", ETIQUETA_TIPO_SOLICITUD));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    private List<Hecho> hechosFlota() {
        List<Hecho> hechos = new ArrayList<>();
        movilService.contarPorEstado().forEach((estado, cantidad) ->
                hechos.add(new Hecho(Map.of("estado", valorDe(estado, ETIQUETA_ESTADO_MOVIL)), cantidad == null ? 0 : cantidad)));
        return hechos;
    }

    private List<Hecho> hechosEquipos() {
        return tableroService.listarEquiposParaMetricas().stream()
                .map(e -> new Hecho(Map.of(
                        "estado", valorDe(e.estado(), ETIQUETA_ESTADO_EQUIPO),
                        "tipo_equipo", valorDe(e.tipo(), ETIQUETA_TIPO_EQUIPO)), 1))
                .toList();
    }

    /** Valor de una dimensión abierta (número de móvil, nombre de insumo): se muestra tal cual. */
    private static Valor valorLibre(String texto, String sinDato) {
        if (texto == null || texto.isBlank()) return new Valor("~", "SIN_DATO", sinDato);
        return new Valor(texto.trim(), texto.trim(), texto.trim());
    }

    /** Valor de una dimensión con código conocido: se ordena según el orden de las etiquetas. */
    private static Valor valorDe(String codigo, Map<String, String> etiquetas) {
        if (codigo == null || !etiquetas.containsKey(codigo)) {
            return new Valor("~", Objects.toString(codigo, "SIN_DATO"), "Sin dato");
        }
        int posicion = new ArrayList<>(etiquetas.keySet()).indexOf(codigo);
        return new Valor(String.format("%03d", posicion), codigo, etiquetas.get(codigo));
    }

    // ─── Utilidades ──────────────────────────────────────────────────────

    private static Map<String, String> mapa(String... claveValor) {
        Map<String, String> mapa = new LinkedHashMap<>();
        for (int i = 0; i < claveValor.length; i += 2) mapa.put(claveValor[i], claveValor[i + 1]);
        return mapa;
    }

    private static Map<String, Map<String, String>> filtros(String dim1, Map<String, String> valores1,
                                                            String dim2, Map<String, String> valores2) {
        Map<String, Map<String, String>> filtros = new LinkedHashMap<>();
        filtros.put(dim1, valores1);
        if (dim2 != null) filtros.put(dim2, valores2);
        return filtros;
    }

    private static String normalizarId(String texto) {
        return texto == null ? "" : sinTildes(texto).replace(' ', '_');
    }

    private static String sinTildes(String texto) {
        if (texto == null) return "";
        return Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
