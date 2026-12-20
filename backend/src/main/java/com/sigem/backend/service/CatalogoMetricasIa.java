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
 * Del personal, solo nombre, apellido y rol en las métricas de guardias (decisión del 19/12/2026). Todas
 * las cifras son exactas, también las de grupos de 1 o 2 casos (decisión del 20/12/2026).
 */
@Component
public class CatalogoMetricasIa {

    static final int MAX_DIAS_PERIODO = 366;
    static final int DIAS_POR_DEFECTO = 30;

    private static final DateTimeFormatter DD_MM_YYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MM_YYYY = DateTimeFormatter.ofPattern("MM/yyyy");

    // ─── Dimensiones ─────────────────────────────────────────────────────

    /** Un valor de una dimensión: {@code orden} para ordenar, {@code codigo} para filtrar, {@code etiqueta} para mostrar. */
    record Valor(String orden, String codigo, String etiqueta) {}

    /** Un hecho a contar: sus valores por dimensión y cuántos casos representa. */
    /**
     * Un registro de origen. {@code cantidad} se suma (o, en los tiempos, son los minutos de un caso) y {@code base}
     * es el denominador de los porcentajes (unidades pedidas); en las demás métricas vale 1.
     */
    record Hecho(Map<String, Valor> valores, long cantidad, long base) {
        Hecho(Map<String, Valor> valores, long cantidad) {
            this(valores, cantidad, 1);
        }
    }

    /**
     * Cómo se resume cada grupo: suma (cantidades), promedio y mediana (tiempos, en minutos o en horas) o
     * porcentaje (suma de cantidades sobre suma de bases).
     */
    public record Medida(String tipo, double divisor, String unidad, String casos) {
        static final Medida SUMA = new Medida("SUMA", 1, null, null);
        static final Medida MINUTOS = new Medida("PROMEDIO", 1, "minutos", "Casos");
        static final Medida HORAS = new Medida("PROMEDIO", 60, "horas", "Casos");
        static final Medida KILOMETROS = new Medida("PROMEDIO", 1, "km", "Móviles");
        static final Medida ANIOS = new Medida("PROMEDIO", 1, "años", "Móviles");
        static final Medida PORCENTAJE = new Medida("PORCENTAJE", 1, null, null);

        boolean esSuma() { return "SUMA".equals(tipo); }
        boolean esPromedio() { return "PROMEDIO".equals(tipo); }
    }

    /** Un grupo sin casos en una métrica de tiempo o de porcentaje (no hay promedio que mostrar). */
    public static final String SIN_CASOS = "sin casos";
    private static final List<String> REPOSICIONES_GESTIONADAS = List.of("COMPLETADA", "PARCIAL", "RECHAZADA");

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
            "guardia_despacho", "Guardia de despacho",
            "despachador", "Despachador",
            "insumo", "Insumo",
            "persona", "Persona",
            "tipo_guardia", "Tipo de guardia",
            "rol", "Rol",
            "dia_semana", "Día de la semana",
            "franja_horaria", "Franja horaria",
            "hora", "Hora",
            "asignacion", "Asignación",
            "base", "Base operativa",
            "tipo_movil", "Tipo de móvil",
            "turno", "Turno",
            "cierre", "Cierre de la guardia",
            "excedida", "Turno excedido",
            "tipo_movimiento", "Tipo de movimiento",
            "tipo_asignacion", "Tipo de evento",
            "resultado", "Resultado",
            "tipo_mantenimiento", "Tipo de mantenimiento");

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
            "MOVIL", "Guardia de móvil", "CENTRAL", "Guardia central", "DESPACHO", "Guardia de despacho");
    static final Map<String, String> ETIQUETA_TIPO_SOLICITUD = mapa(
            "MOVIL", "Pedido de móvil", "INTERNA", "Solicitud interna");
    static final Map<String, String> ETIQUETA_ASIGNACION = mapa(
            "CON_MOVIL", "Con móvil asignado", "SIN_MOVIL", "Sin móvil asignado");
    static final Map<String, String> ETIQUETA_TIPO_MOVIL = mapa(
            "AMBULANCIA_UTIM", "Ambulancia UTIM", "AMBULANCIA_TRASLADO", "Ambulancia de traslado",
            "VEHICULO_APOYO", "Vehículo de apoyo", "OTRO", "Otro");
    static final Map<String, String> ETIQUETA_PRIORIDAD_REPOSICION = mapa(
            "URGENTE", "Urgente", "NORMAL", "Normal", "PROGRAMADA", "Programada");
    static final Map<String, String> ETIQUETA_TURNO = turnos();
    static final Map<String, String> ETIQUETA_CIERRE_GUARDIA = mapa(
            "MANUAL", "Cerrada por el personal", "AUTOMATICA", "Cerrada automáticamente", "EN_CURSO", "En curso");
    static final Map<String, String> ETIQUETA_EXCEDIDA = mapa(
            "NO", "Dentro del turno", "SI", "Excedió el turno");
    static final Map<String, String> ETIQUETA_TIPO_MOVIMIENTO = mapa(
            "ALTA", "Alta inicial", "INGRESO", "Ingreso", "AJUSTE_POSITIVO", "Ajuste positivo",
            "AJUSTE_NEGATIVO", "Ajuste negativo", "ENTREGA_REPOSICION", "Entrega por reposición");
    static final Map<String, String> ETIQUETA_TIPO_ASIGNACION = mapa(
            "ASIGNACION_INICIAL", "Asignación inicial", "RECHAZO", "Rechazo",
            "REASIGNACION_DESPACHADOR", "Reasignación del despacho", "CANCELACION", "Cancelación",
            "FIN_DE_TURNO", "Fin de turno");
    static final Map<String, String> ETIQUETA_RESULTADO_CONTROL = mapa(
            "CONFORME", "Conforme", "CON_NOVEDADES", "Con novedades");
    static final Map<String, String> ETIQUETA_TIPO_MANTENIMIENTO = mapa(
            "PREVENTIVO", "Preventivo", "CORRECTIVO", "Correctivo");
    private static final String[] DIAS_SEMANA = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};
    static final Map<String, String> ETIQUETA_FRANJA = mapa(
            "MADRUGADA", "Madrugada (0 a 6 h)", "MANANA", "Mañana (6 a 12 h)", "TARDE", "Tarde (12 a 18 h)",
            "NOCHE", "Noche (18 a 24 h)");

    private static Map<String, String> turnos() {
        Map<String, String> turnos = new LinkedHashMap<>();
        for (com.sigem.backend.model.TurnoGuardia t : com.sigem.backend.model.TurnoGuardia.values()) {
            turnos.put(t.getCodigo(), t.getEtiqueta());
        }
        return turnos;
    }

    // ─── Métricas ────────────────────────────────────────────────────────

    /**
     * Una métrica del catálogo. {@code principales}: dimensiones posibles para las filas (la primera es la
     * de por defecto); {@code desgloses}: dimensiones posibles para las columnas; {@code filtros}: valores
     * admitidos (códigos, en orden) por cada dimensión filtrable. Sin período = estado actual.
     */
    public record DefinicionMetrica(String id, String nombre, String descripcion, List<String> principales,
                                    List<String> desgloses, Map<String, Map<String, String>> filtros,
                                    boolean usaPeriodo, BiFunction<CatalogoMetricasIa, Periodo, List<Hecho>> hechos,
                                    String unidad, boolean ranking, Medida medida) {

        DefinicionMetrica(String id, String nombre, String descripcion, List<String> principales,
                          List<String> desgloses, Map<String, Map<String, String>> filtros,
                          boolean usaPeriodo, BiFunction<CatalogoMetricasIa, Periodo, List<Hecho>> hechos) {
            this(id, nombre, descripcion, principales, desgloses, filtros, usaPeriodo, hechos, "Cantidad", false,
                    Medida.SUMA);
        }

        DefinicionMetrica conUnidad(String otraUnidad) {
            return new DefinicionMetrica(id, nombre, descripcion, principales, desgloses, filtros, usaPeriodo, hechos,
                    otraUnidad, ranking, medida);
        }

        /** Promedio y mediana (tiempos) o porcentaje en lugar de la suma. */
        DefinicionMetrica conMedida(Medida otraMedida) {
            return new DefinicionMetrica(id, nombre, descripcion, principales, desgloses, filtros, usaPeriodo, hechos,
                    unidad, ranking, otraMedida);
        }


        /** Filas ordenadas de mayor a menor, las primeras {@link #FILAS_RANKING} y el resto en "Otros (n)". */
        DefinicionMetrica enRanking() {
            return new DefinicionMetrica(id, nombre, descripcion, principales, desgloses, filtros, usaPeriodo, hechos,
                    unidad, true, medida);
        }
    }

    private static final List<DefinicionMetrica> METRICAS = List.of(
            new DefinicionMetrica("incidentes_por_periodo", "Incidentes por período",
                    "Cantidad de incidentes registrados (por fecha de asignación) agrupados por día, semana, mes, día "
                            + "de la semana, franja horaria (madrugada, mañana, tarde, noche) u hora, en hora de Argentina. "
                            + "Sirve para saber qué días y horarios concentran más incidentes. Se puede desglosar por "
                            + "prioridad, estado, día de la semana o franja horaria y filtrar por prioridad o estado.",
                    List.of("dia", "semana", "mes", "dia_semana", "franja_horaria", "hora"),
                    List.of("prioridad", "estado", "dia_semana", "franja_horaria"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD, "estado", ETIQUETA_ESTADO_INCIDENTE),
                    true, CatalogoMetricasIa::hechosIncidentes),
            new DefinicionMetrica("incidentes_por_prioridad", "Incidentes por prioridad",
                    "Cantidad de incidentes del período por prioridad (alta, media, baja). "
                            + "Se puede desglosar por estado o mes y filtrar por estado.",
                    List.of("prioridad"), List.of("estado", "mes", "dia_semana", "franja_horaria"),
                    filtros("estado", ETIQUETA_ESTADO_INCIDENTE, null, null),
                    true, CatalogoMetricasIa::hechosIncidentes),
            new DefinicionMetrica("incidentes_por_estado", "Incidentes por estado",
                    "Cantidad de incidentes del período por estado (pendiente, en proceso, finalizado, cancelado, etc.). "
                            + "El desglose asignacion separa los que tuvieron móvil de los que no (por ejemplo, cancelados "
                            + "antes de asignar uno). Se puede desglosar por prioridad, mes, asignación, día de la semana o "
                            + "franja horaria y filtrar por prioridad, estado o asignación.",
                    List.of("estado"), List.of("prioridad", "mes", "asignacion", "dia_semana", "franja_horaria"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD, "estado", ETIQUETA_ESTADO_INCIDENTE, "asignacion", ETIQUETA_ASIGNACION),
                    true, CatalogoMetricasIa::hechosIncidentes),
            new DefinicionMetrica("flota_por_estado", "Flota por estado",
                    "Cantidad de móviles (ambulancias) por estado en este momento. Se puede agrupar o desglosar por "
                            + "tipo de móvil (UTIM, traslado, apoyo) o base operativa y filtrar por estado o tipo. "
                            + "No depende del período.",
                    List.of("estado", "tipo_movil", "base"), List.of("estado", "tipo_movil", "base"),
                    filtros("estado", ETIQUETA_ESTADO_MOVIL, "tipo_movil", ETIQUETA_TIPO_MOVIL),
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
                            + "agrupar o desglosar por tipo de pedido o mes, agrupar por móvil (qué móviles piden más; "
                            + "agrupado por móvil no cuenta las solicitudes internas), "
                            + "desglosar por prioridad (urgente, normal, programada) y filtrar por estado, tipo o prioridad.",
                    List.of("estado", "tipo_solicitud", "mes", "movil"), List.of("tipo_solicitud", "mes", "estado", "prioridad"),
                    filtros("estado", ETIQUETA_ESTADO_REPOSICION, "tipo_solicitud", ETIQUETA_TIPO_SOLICITUD,
                            "prioridad", ETIQUETA_PRIORIDAD_REPOSICION),
                    true, CatalogoMetricasIa::hechosReposiciones),
            new DefinicionMetrica("incidentes_por_movil", "Incidentes por móvil",
                    "Ranking de móviles (por número interno) según la cantidad de incidentes del período, de mayor a "
                            + "menor: los " + FILAS_RANKING + " primeros y el resto sumado en \"Otros\". Sirve para saber qué "
                            + "móvil atendió más incidentes. Solo cuenta incidentes con móvil asignado: los cancelados "
                            + "antes de asignar uno no figuran. Agrupado por base da los incidentes de cada base operativa. "
                            + "Se puede desglosar por prioridad, estado o mes y filtrar por prioridad o estado.",
                    List.of("movil", "base"), List.of("prioridad", "estado", "mes"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD, "estado", ETIQUETA_ESTADO_INCIDENTE),
                    true, CatalogoMetricasIa::hechosIncidentesConMovil).enRanking(),
            new DefinicionMetrica("incidentes_por_guardia_despacho", "Incidentes por guardia de despacho",
                    "Incidentes registrados durante cada guardia de despacho (quién estuvo de guardia, en qué turno "
                            + "y qué día), de mayor a menor. Agrupado por despachador da los incidentes que registró cada "
                            + "uno. Los incidentes registrados antes de que existiera la guardia del despachador figuran "
                            + "como \"Sin guardia registrada\". Se puede desglosar por prioridad, estado o mes y filtrar "
                            + "por prioridad o estado. Para saber quién estuvo de guardia y en qué horario, usar las "
                            + "métricas de guardias por persona filtradas por el rol Despacho.",
                    List.of("guardia_despacho", "despachador"), List.of("prioridad", "estado", "mes"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD, "estado", ETIQUETA_ESTADO_INCIDENTE),
                    true, CatalogoMetricasIa::hechosIncidentes).enRanking(),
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
                            + "enfermería. Se puede desglosar por rol, tipo de guardia (móvil o central), turno, móvil o mes y "
                            + "filtrar por rol, tipo de guardia o turno.",
                    List.of("persona"), List.of("rol", "tipo_guardia", "turno", "movil", "mes"),
                    filtros("rol", ETIQUETA_ROL_PERSONAL, "tipo_guardia", ETIQUETA_TIPO_GUARDIA, "turno", ETIQUETA_TURNO),
                    true, CatalogoMetricasIa::hechosGuardias).conUnidad("Horas").enRanking(),
            new DefinicionMetrica("guardias_por_persona", "Guardias por persona",
                    "Ranking del personal (nombre y apellido) según la cantidad de guardias finalizadas que empezaron "
                            + "en el período, de mayor a menor, incluidos quienes no hicieron ninguna. Sirve para \"quién hizo "
                            + "más (o menos) guardias\"; para las de 24 horas filtrá por turno 7-7 u 8-8, para las de 12 horas "
                            + "por 7-19, 8-20, 19-7 o 20-8. Para enfermeros filtrá por rol ENF. Se puede desglosar por rol, "
                            + "tipo de guardia, turno, móvil o mes y filtrar por rol, tipo de guardia o turno. Las guardias "
                            + "centrales figuran como \"Sin móvil (guardia central)\".",
                    List.of("persona"), List.of("rol", "tipo_guardia", "turno", "movil", "mes"),
                    filtros("rol", ETIQUETA_ROL_PERSONAL, "tipo_guardia", ETIQUETA_TIPO_GUARDIA, "turno", ETIQUETA_TURNO),
                    true, CatalogoMetricasIa::hechosCantidadGuardias).conUnidad("Guardias").enRanking(),
            new DefinicionMetrica("guardias_por_cierre", "Guardias por forma de cierre",
                    "Cantidad de guardias que empezaron en el período. Dimensión cierre: cerradas por el personal, "
                            + "cerradas automáticamente por el sistema o todavía en curso. Dimensión excedida: si la guardia "
                            + "excedió su turno (por ejemplo, por un incidente en curso) o terminó dentro del turno; una "
                            + "guardia excedida puede haberse cerrado sola, así que cuenta en las dos. Se puede agrupar o "
                            + "desglosar por cierre, excedida, tipo de guardia, turno, móvil (cuántas guardias tuvo cada móvil; las "
                            + "centrales van como \"Sin móvil\") o mes y filtrar por cierre, excedida o "
                            + "tipo. No muestra personas ni roles.",
                    List.of("cierre", "excedida", "tipo_guardia", "turno", "movil", "mes"),
                    List.of("cierre", "excedida", "tipo_guardia", "turno", "movil", "mes"),
                    filtros("cierre", ETIQUETA_CIERRE_GUARDIA, "excedida", ETIQUETA_EXCEDIDA, "tipo_guardia", ETIQUETA_TIPO_GUARDIA),
                    true, CatalogoMetricasIa::hechosCierresGuardia),
            new DefinicionMetrica("consumo_por_movil", "Consumo de insumos por móvil",
                    "Ranking de móviles según las unidades de insumos que consumieron en el período, de mayor a menor, "
                            + "incluidos los que no consumieron. Sirve para saber qué móvil consume más. Se puede desglosar "
                            + "por categoría o mes y filtrar por categoría.",
                    List.of("movil"), List.of("categoria", "mes"),
                    filtros("categoria", ETIQUETA_CATEGORIA_INSUMO),
                    true, CatalogoMetricasIa::hechosConsumoConMovil).conUnidad("Unidades").enRanking(),
            new DefinicionMetrica("stock_por_insumo", "Stock actual por insumo",
                    "Unidades en stock de cada insumo del depósito central en este momento; cada fila muestra también "
                            + "su mínimo. Ranking: con orden menor da los insumos con menos stock. Se puede desglosar por "
                            + "situación de stock y filtrar por situación (sin stock, bajo mínimo, suficiente) o categoría. "
                            + "No depende del período.",
                    List.of("insumo"), List.of("situacion_stock"),
                    filtros("situacion_stock", ETIQUETA_SITUACION_STOCK, "categoria", ETIQUETA_CATEGORIA_INSUMO),
                    false, (catalogo, periodo) -> catalogo.hechosStockPorInsumo()).conUnidad("Unidades en stock").enRanking(),
            new DefinicionMetrica("movimientos_deposito", "Movimientos del depósito central",
                    "Unidades que entraron o salieron del depósito central en el período, por tipo de movimiento: alta "
                            + "inicial, ingreso, ajuste positivo, ajuste negativo o entrega por reposición. Se puede agrupar "
                            + "por categoría o mes, desglosar por categoría, mes o tipo y filtrar por tipo o categoría.",
                    List.of("tipo_movimiento", "categoria", "mes"), List.of("categoria", "mes", "tipo_movimiento"),
                    filtros("tipo_movimiento", ETIQUETA_TIPO_MOVIMIENTO, "categoria", ETIQUETA_CATEGORIA_INSUMO),
                    true, CatalogoMetricasIa::hechosMovimientos).conUnidad("Unidades"),
            new DefinicionMetrica("asignaciones_por_tipo", "Asignaciones de incidentes por tipo",
                    "Cantidad de eventos de asignación de incidentes en el período: asignación inicial, rechazo del "
                            + "equipo, reasignación del despacho, cancelación o fin de turno. Sirve para saber cuántos "
                            + "incidentes se rechazaron o reasignaron. Se puede agrupar por móvil o mes, desglosar por tipo "
                            + "o mes y filtrar por tipo.",
                    List.of("tipo_asignacion", "movil", "mes"), List.of("tipo_asignacion", "mes"),
                    filtros("tipo_asignacion", ETIQUETA_TIPO_ASIGNACION),
                    true, CatalogoMetricasIa::hechosAsignaciones),
            new DefinicionMetrica("controles_por_resultado", "Controles de móvil por resultado",
                    "Cantidad de controles de móvil (revisión de insumos y equipos) hechos en el período, conformes o con "
                            + "novedades. Se puede agrupar por móvil o mes, desglosar por resultado o mes y filtrar por resultado.",
                    List.of("resultado", "movil", "mes"), List.of("resultado", "mes"),
                    filtros("resultado", ETIQUETA_RESULTADO_CONTROL),
                    true, CatalogoMetricasIa::hechosControles),
            new DefinicionMetrica("faltantes_en_controles", "Faltantes encontrados en los controles",
                    "Ranking de móviles según los faltantes de insumos encontrados en sus controles del período, de mayor "
                            + "a menor, incluidos los que no tuvieron. Se puede desglosar por mes.",
                    List.of("movil"), List.of("mes"), Map.of(),
                    true, CatalogoMetricasIa::hechosFaltantes).conUnidad("Faltantes").enRanking(),
            new DefinicionMetrica("mantenimientos_por_tipo", "Mantenimientos de equipos médicos",
                    "Cantidad de mantenimientos de equipos médicos realizados en el período, preventivos o correctivos. "
                            + "Se puede agrupar por tipo de equipo o mes, desglosar por tipo de equipo, mes o tipo de "
                            + "mantenimiento y filtrar por tipo de mantenimiento o de equipo.",
                    List.of("tipo_mantenimiento", "tipo_equipo", "mes"), List.of("tipo_equipo", "mes", "tipo_mantenimiento"),
                    filtros("tipo_mantenimiento", ETIQUETA_TIPO_MANTENIMIENTO, "tipo_equipo", ETIQUETA_TIPO_EQUIPO),
                    true, CatalogoMetricasIa::hechosMantenimientos),
            new DefinicionMetrica("incidentes_tiempo_respuesta", "Tiempo de respuesta de los incidentes",
                    "Minutos desde la asignación del incidente hasta que el móvil llegó al lugar: promedio, mediana y "
                            + "cantidad de casos. Solo incidentes con llegada registrada. Se mide desde la última "
                            + "asignación: en un incidente reasignado no incluye el tiempo previo a la reasignación (para "
                            + "saber cuántos hubo, usá asignaciones_por_tipo). Se puede agrupar por prioridad, "
                            + "móvil, base, franja horaria, día de la semana, semana o mes, desglosar por prioridad, franja "
                            + "horaria o mes y filtrar por prioridad.",
                    List.of("prioridad", "movil", "base", "franja_horaria", "dia_semana", "semana", "mes"),
                    List.of("prioridad", "franja_horaria", "mes"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD),
                    true, CatalogoMetricasIa::hechosTiempoRespuesta).conMedida(Medida.MINUTOS),
            new DefinicionMetrica("incidentes_duracion", "Duración de los incidentes",
                    "Minutos desde la asignación hasta el cierre de los incidentes finalizados (cuánto tiempo estuvo "
                            + "ocupado el móvil): promedio, mediana y cantidad de casos. Se mide desde la última asignación, "
                            + "como el tiempo de respuesta. Se puede agrupar por prioridad, "
                            + "móvil, base, franja horaria, día de la semana, semana o mes, desglosar por prioridad, franja "
                            + "horaria o mes y filtrar por prioridad.",
                    List.of("prioridad", "movil", "base", "franja_horaria", "dia_semana", "semana", "mes"),
                    List.of("prioridad", "franja_horaria", "mes"),
                    filtros("prioridad", ETIQUETA_PRIORIDAD),
                    true, CatalogoMetricasIa::hechosDuracion).conMedida(Medida.MINUTOS),
            new DefinicionMetrica("tiempo_atencion_reposiciones", "Tiempo de atención de las reposiciones",
                    "Horas desde que un móvil pidió una reposición hasta que el coordinador la gestionó (completada, "
                            + "parcial o rechazada): promedio, mediana y cantidad de pedidos, como el tiempo de atención "
                            + "del Tablero. Solo pedidos de móviles: las solicitudes internas no registran la hora en que "
                            + "se completan. Se puede agrupar por estado, prioridad, móvil o mes, desglosar por estado, "
                            + "prioridad o mes y filtrar por estado o prioridad.",
                    List.of("estado", "prioridad", "movil", "mes"),
                    List.of("estado", "prioridad", "mes"),
                    filtros("estado", ETIQUETA_ESTADO_REPOSICION, "prioridad", ETIQUETA_PRIORIDAD_REPOSICION),
                    true, CatalogoMetricasIa::hechosAtencionReposiciones).conMedida(Medida.HORAS),
            new DefinicionMetrica("cumplimiento_reposiciones", "Cumplimiento de las reposiciones",
                    "Porcentaje de las unidades pedidas que se entregaron, en los pedidos ya gestionados (completados, "
                            + "parciales o rechazados), con las unidades pedidas y entregadas. Se puede agrupar por tipo de "
                            + "pedido, categoría de insumo, móvil, prioridad, estado o mes, desglosar por tipo, categoría, "
                            + "estado o mes y filtrar por estado, tipo, categoría o prioridad.",
                    List.of("tipo_solicitud", "categoria", "movil", "prioridad", "estado", "mes"),
                    List.of("tipo_solicitud", "categoria", "estado", "mes"),
                    filtros("estado", ETIQUETA_ESTADO_REPOSICION, "tipo_solicitud", ETIQUETA_TIPO_SOLICITUD,
                            "categoria", ETIQUETA_CATEGORIA_INSUMO, "prioridad", ETIQUETA_PRIORIDAD_REPOSICION),
                    true, CatalogoMetricasIa::hechosCumplimiento).conUnidad("Cumplimiento (%)").conMedida(Medida.PORCENTAJE),
            new DefinicionMetrica("faltantes_stock_movil", "Faltantes de insumos frente al stock estándar",
                    "Unidades que le faltan hoy a cada móvil para llegar al stock estándar de su tipo (lo recomendado "
                            + "menos lo cargado, sin contar lo que sobra ni los equipos reutilizables). Ranking por móvil, "
                            + "incluidos los que están completos; agrupado por insumo o categoría muestra qué falta en toda "
                            + "la flota. Se puede desglosar por categoría y filtrar por categoría o tipo de móvil. No "
                            + "depende del período.",
                    List.of("movil", "insumo", "categoria"), List.of("categoria"),
                    filtros("categoria", ETIQUETA_CATEGORIA_INSUMO, "tipo_movil", ETIQUETA_TIPO_MOVIL),
                    false, (catalogo, periodo) -> catalogo.hechosFaltantesStock()).conUnidad("Unidades faltantes").enRanking(),
            new DefinicionMetrica("guardias_activas", "Guardias activas ahora",
                    "Cantidad de guardias activas en este momento, por tipo (de móvil o central), móvil o turno. No "
                            + "muestra personas. Se puede desglosar por turno o tipo y filtrar por tipo. No depende del período.",
                    List.of("tipo_guardia", "movil", "turno"), List.of("turno", "tipo_guardia"),
                    filtros("tipo_guardia", ETIQUETA_TIPO_GUARDIA),
                    false, (catalogo, periodo) -> catalogo.hechosGuardiasActivas()),
            new DefinicionMetrica("equipos_por_movil", "Equipos médicos asignados por móvil",
                    "Cantidad de equipos médicos asignados hoy a cada móvil, incluidos los que no tienen ninguno. Se "
                            + "puede agrupar por tipo de equipo, desglosar por tipo o estado del equipo y filtrar por tipo. "
                            + "No depende del período.",
                    List.of("movil", "tipo_equipo"), List.of("tipo_equipo", "estado"),
                    filtros("tipo_equipo", ETIQUETA_TIPO_EQUIPO),
                    false, (catalogo, periodo) -> catalogo.hechosEquiposAsignados()).conUnidad("Equipos").enRanking(),
            new DefinicionMetrica("kilometraje_moviles", "Kilometraje de los móviles",
                    "Kilometraje actual de cada móvil (agrupado por móvil) o promedio y mediana de la flota por tipo de "
                            + "móvil, base o estado. Se puede desglosar por tipo o estado y filtrar por tipo o estado. No "
                            + "depende del período.",
                    List.of("movil", "tipo_movil", "base", "estado"), List.of("tipo_movil", "estado"),
                    filtros("tipo_movil", ETIQUETA_TIPO_MOVIL, "estado", ETIQUETA_ESTADO_MOVIL),
                    false, (catalogo, periodo) -> catalogo.hechosMoviles(true)).conMedida(Medida.KILOMETROS),
            new DefinicionMetrica("antiguedad_moviles", "Antigüedad de los móviles",
                    "Años de antigüedad de cada móvil según su año de fabricación (agrupado por móvil) o promedio y "
                            + "mediana de la flota por tipo de móvil, base o estado. Se puede desglosar por tipo o estado y "
                            + "filtrar por tipo o estado. No depende del período.",
                    List.of("movil", "tipo_movil", "base", "estado"), List.of("tipo_movil", "estado"),
                    filtros("tipo_movil", ETIQUETA_TIPO_MOVIL, "estado", ETIQUETA_ESTADO_MOVIL),
                    false, (catalogo, periodo) -> catalogo.hechosMoviles(false)).conMedida(Medida.ANIOS)
    );

    private final IncidenteService incidenteService;
    private final MovilService movilService;
    private final TableroService tableroService;
    private final DatosMetricasIaService datos;
    private final Clock clock;

    public CatalogoMetricasIa(IncidenteService incidenteService, MovilService movilService,
                              TableroService tableroService, DatosMetricasIaService datos, Clock clock) {
        this.incidenteService = incidenteService;
        this.movilService = movilService;
        this.tableroService = tableroService;
        this.datos = datos;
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
        /**
         * Sin casos en el período. En las métricas del estado actual (sin período) un total en cero es la respuesta
         * (ningún faltante, ninguna guardia activa), no falta de datos.
         */
        public boolean sinDatos() { return totalCasos == 0 && consulta.getDesde() != null; }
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

        // Filas y total salen de los mismos registros: uno sin la dimensión de las filas (por ejemplo, una
        // solicitud interna agrupada por móvil) no entra en ninguna fila, así que tampoco suma al total.
        String filas = agrupacion.get(0);
        hechos = hechos.stream().filter(h -> h.valores().get(filas) != null).toList();

        if (rankea) {
            hechos = rankear(hechos, filas, menor, limite);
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

        if (!metrica.medida().esSuma()) {
            SeccionInformeDTO tabla = agrupacion.size() == 1
                    ? tablaMedidaSimple(metrica, agrupacion.get(0), hechos)
                    : tablaMedidaCruzada(metrica, agrupacion.get(0), agrupacion.get(1), hechos);
            return new ResultadoMetrica(normalizada, tabla, hechos.size());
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
    /** Un registro en cero por móvil, con su tipo, para que un filtro por tipo de móvil también lo descarte. */
    private static List<Hecho> movilesEnCero(List<com.sigem.backend.model.Movil> moviles) {
        return moviles.stream()
                .filter(m -> m.getNumeroInterno() != null && !m.getNumeroInterno().isBlank())
                .map(m -> {
                    Map<String, Valor> valores = new LinkedHashMap<>();
                    valores.put("movil", valorLibre(m.getNumeroInterno(), null));
                    valores.put("tipo_movil", valorDe(m.getTipoMovil() == null ? null : m.getTipoMovil().name(),
                            ETIQUETA_TIPO_MOVIL));
                    return new Hecho(valores, 0);
                })
                .toList();
    }

    private List<Hecho> universo(String metrica) {
        return switch (metrica) {
            case "consumo_por_insumo" -> tableroService.listarInsumosParaMetricas().stream()
                    .filter(i -> i.insumo() != null && !i.insumo().isBlank())
                    .map(i -> new Hecho(new LinkedHashMap<>(Map.of(
                            "insumo", valorLibre(i.insumo(), null),
                            "categoria", valorDe(i.categoria(), ETIQUETA_CATEGORIA_INSUMO))), 0))
                    .toList();
            case "incidentes_por_movil", "consumo_por_movil", "faltantes_en_controles", "equipos_por_movil" ->
                    movilesEnCero(movilService.listarTodos());
            // Solo los móviles cuyo tipo tiene stock estándar: sin estándar no se puede decir que estén completos.
            case "faltantes_stock_movil" -> {
                java.util.Set<String> tiposConEstandar = new java.util.HashSet<>();
                datos.listarStockEstandar().forEach(e -> tiposConEstandar.add(e.tipoMovil()));
                yield movilesEnCero(movilService.listarTodos().stream()
                        .filter(m -> m.getTipoMovil() != null && tiposConEstandar.contains(m.getTipoMovil().name()))
                        .toList());
            }
            case "horas_guardia_por_persona", "guardias_por_persona" -> tableroService.listarPersonalParaMetricas().stream()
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
        conteo.forEach((valor, cantidad) -> filas.add(List.of(valor.etiqueta(), cantidad)));

        SeccionInformeDTO tabla = new SeccionInformeDTO();
        tabla.setTitulo(metrica.nombre());
        tabla.setColumnas(List.of(nombreDimension(dimension), metrica.unidad()));
        tabla.setFilas(filas);
        tabla.setTotales(List.of("Total", total));
        return tabla;
    }

    private static SeccionInformeDTO tablaCruzada(DefinicionMetrica metrica, String filasDim, String columnasDim,
                                                  List<Hecho> hechos, long total) {
        // Un registro en cero sin la dimensión de las filas (por ejemplo, un estado sin móviles) no arma fila ni columna.
        List<Hecho> conFila = hechos.stream().filter(h -> h.valores().get(filasDim) != null).toList();
        List<Valor> columnas = new ArrayList<>(contar(conFila, columnasDim).keySet());
        Map<Valor, List<Hecho>> porFila = new TreeMap<>(Comparator.comparing(Valor::orden));
        conFila.forEach(h -> porFila.computeIfAbsent(h.valores().get(filasDim), k -> new ArrayList<>()).add(h));

        List<List<Object>> filas = new ArrayList<>();
        porFila.forEach((valorFila, hechosFila) -> {
            Map<Valor, Long> conteo = contar(hechosFila, columnasDim);
            List<Object> fila = new ArrayList<>();
            fila.add(valorFila.etiqueta());
            columnas.forEach(c -> fila.add(conteo.getOrDefault(c, 0L)));
            fila.add(hechosFila.stream().mapToLong(Hecho::cantidad).sum());
            filas.add(fila);
        });

        Map<Valor, Long> totalesColumna = contar(conFila, columnasDim);
        List<Object> totales = new ArrayList<>();
        totales.add("Total");
        columnas.forEach(c -> totales.add(totalesColumna.get(c)));
        totales.add(total);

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
            return new Hecho(copia, h.cantidad(), h.base());
        }).toList();
    }

    // ─── Tablas de tiempos y porcentajes ─────────────────────────────────

    /** Lo acumulado de un grupo: suma de cantidades y de bases, y el valor de cada caso (para la mediana). */
    private static final class Acumulado {
        private long cantidad;
        private long base;
        private final List<Long> valores = new ArrayList<>();

        void sumar(Hecho h) {
            cantidad += h.cantidad();
            base += h.base();
            valores.add(h.cantidad());
        }

        long casos() { return valores.size(); }
    }

    private static Map<Valor, Acumulado> acumular(List<Hecho> hechos, String dimension) {
        Map<Valor, Acumulado> grupos = new TreeMap<>(Comparator.comparing(Valor::orden));
        hechos.forEach(h -> {
            Valor v = h.valores().get(dimension);
            if (v != null) grupos.computeIfAbsent(v, k -> new Acumulado()).sumar(h);
        });
        return grupos;
    }

    private static Acumulado acumularTodo(List<Hecho> hechos) {
        Acumulado todo = new Acumulado();
        hechos.forEach(todo::sumar);
        return todo;
    }

    /** Promedio (tiempos) o porcentaje del grupo con un decimal. */
    private static Object valorMedido(DefinicionMetrica metrica, Acumulado grupo) {
        if (grupo == null || grupo.casos() == 0) return SIN_CASOS;
        if (!metrica.medida().esPromedio()) {
            return grupo.base == 0 ? SIN_CASOS : redondear(100.0 * grupo.cantidad / grupo.base);
        }
        return redondear((double) grupo.cantidad / grupo.casos() / metrica.medida().divisor());
    }

    private static Object mediana(DefinicionMetrica metrica, Acumulado grupo) {
        if (grupo.casos() == 0) return SIN_CASOS;
        List<Long> orden = grupo.valores.stream().sorted().toList();
        int n = orden.size();
        double medio = n % 2 == 1 ? orden.get(n / 2) : (orden.get(n / 2 - 1) + orden.get(n / 2)) / 2.0;
        return redondear(medio / metrica.medida().divisor());
    }

    private static double redondear(double valor) {
        return Math.round(valor * 10) / 10.0;
    }

    private static List<Object> filaMedida(DefinicionMetrica metrica, String etiqueta, Acumulado grupo) {
        if (metrica.medida().esPromedio()) {
            return List.of(etiqueta, valorMedido(metrica, grupo), mediana(metrica, grupo), grupo.casos());
        }
        return List.of(etiqueta, valorMedido(metrica, grupo), grupo.base, grupo.cantidad);
    }

    private static SeccionInformeDTO tablaMedidaSimple(DefinicionMetrica metrica, String dimension, List<Hecho> hechos) {
        List<List<Object>> filas = new ArrayList<>();
        acumular(hechos, dimension).forEach((valor, grupo) -> filas.add(filaMedida(metrica, valor.etiqueta(), grupo)));

        String unidad = metrica.medida().unidad();
        SeccionInformeDTO tabla = new SeccionInformeDTO();
        tabla.setTitulo(metrica.nombre());
        tabla.setColumnas(metrica.medida().esPromedio()
                ? List.of(nombreDimension(dimension), "Promedio (" + unidad + ")", "Mediana (" + unidad + ")",
                        metrica.medida().casos())
                : List.of(nombreDimension(dimension), metrica.unidad(), "Unidades pedidas", "Unidades entregadas"));
        tabla.setFilas(filas);
        tabla.setTotales(filaMedida(metrica, "General", acumularTodo(hechos)));
        return tabla;
    }

    /** Cada celda es el promedio (o el porcentaje) del cruce; la última columna y la última fila, el del total. */
    private static SeccionInformeDTO tablaMedidaCruzada(DefinicionMetrica metrica, String filasDim, String columnasDim,
                                                        List<Hecho> hechos) {
        List<Valor> columnas = new ArrayList<>(acumular(hechos, columnasDim).keySet());
        Map<Valor, List<Hecho>> porFila = new TreeMap<>(Comparator.comparing(Valor::orden));
        hechos.forEach(h -> porFila.computeIfAbsent(h.valores().get(filasDim), k -> new ArrayList<>()).add(h));

        List<List<Object>> filas = new ArrayList<>();
        porFila.forEach((valorFila, hechosFila) -> {
            Map<Valor, Acumulado> grupos = acumular(hechosFila, columnasDim);
            List<Object> fila = new ArrayList<>();
            fila.add(valorFila.etiqueta());
            columnas.forEach(c -> fila.add(valorMedido(metrica, grupos.get(c))));
            fila.add(valorMedido(metrica, acumularTodo(hechosFila)));
            filas.add(fila);
        });

        Map<Valor, Acumulado> porColumna = acumular(hechos, columnasDim);
        List<Object> totales = new ArrayList<>();
        totales.add("General");
        columnas.forEach(c -> totales.add(valorMedido(metrica, porColumna.get(c))));
        totales.add(valorMedido(metrica, acumularTodo(hechos)));

        List<String> encabezados = new ArrayList<>();
        encabezados.add(nombreDimension(filasDim));
        columnas.forEach(c -> encabezados.add(c.etiqueta()));
        encabezados.add("General");

        SeccionInformeDTO tabla = new SeccionInformeDTO();
        tabla.setTitulo(metrica.nombre() + ", por " + nombreDimension(filasDim).toLowerCase(Locale.ROOT)
                + " y " + nombreDimension(columnasDim).toLowerCase(Locale.ROOT));
        tabla.setColumnas(encabezados);
        tabla.setFilas(filas);
        tabla.setTotales(totales);
        return tabla;
    }

    // ─── Fuentes de datos (solo agregados) ───────────────────────────────

    private List<Hecho> hechosIncidentes(Periodo periodo) {
        return incidenteService.listarParaMetricas(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(i -> i.fecha() != null)
                .map(i -> {
                    Map<String, Valor> valores = valoresDeFecha(i.fecha());
                    valores.put("prioridad", valorDe(i.prioridad() == null ? null : i.prioridad().name(), ETIQUETA_PRIORIDAD));
                    valores.put("estado", valorDe(i.estado() == null ? null : i.estado().name(), ETIQUETA_ESTADO_INCIDENTE));
                    boolean conMovil = i.movil() != null && !i.movil().isBlank();
                    valores.put("asignacion", valorDe(conMovil ? "CON_MOVIL" : "SIN_MOVIL", ETIQUETA_ASIGNACION));
                    if (conMovil) {
                        valores.put("movil", valorLibre(i.movil(), null));
                        valores.put("base", valorLibre(i.base(), "Sin base asignada"));
                    }
                    valores.put("guardia_despacho", valorLibre(i.guardiaDespacho(), "Sin guardia registrada"));
                    valores.put("despachador", valorLibre(i.despachador(), "Sin guardia registrada"));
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
        LocalDateTime local = fechaUtc.atOffset(ZoneOffset.UTC).atZoneSameInstant(RelojConfig.ZONA_NEGOCIO).toLocalDateTime();
        Map<String, Valor> valores = valoresDeDia(local.toLocalDate());
        int hora = local.getHour();
        String franja = hora < 6 ? "MADRUGADA" : hora < 12 ? "MANANA" : hora < 18 ? "TARDE" : "NOCHE";
        valores.put("franja_horaria", valorDe(franja, ETIQUETA_FRANJA));
        valores.put("hora", new Valor(String.format("%02d", hora), String.valueOf(hora), hora + " h"));
        return valores;
    }

    /** Día, semana, mes y día de la semana de una fecha ya en hora de Argentina. */
    private static Map<String, Valor> valoresDeDia(LocalDate dia) {
        LocalDate lunes = dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Map<String, Valor> valores = new LinkedHashMap<>();
        int diaSemana = dia.getDayOfWeek().getValue();
        valores.put("dia_semana", new Valor(String.valueOf(diaSemana), DIAS_SEMANA[diaSemana - 1].toUpperCase(Locale.ROOT),
                DIAS_SEMANA[diaSemana - 1]));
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
                    if (c.movil() != null && !c.movil().isBlank()) valores.put("movil", valorLibre(c.movil(), null));
                    return new Hecho(valores, c.unidades());
                })
                .toList();
    }

    /** Cada guardia finalizada cuenta 1, aunque haya durado menos de media hora (0 horas redondeadas). */
    private List<Hecho> hechosCantidadGuardias(Periodo periodo) {
        return guardiasComoHechos(periodo, false).stream().map(h -> new Hecho(h.valores(), 1)).toList();
    }

    private List<Hecho> hechosGuardias(Periodo periodo) {
        return guardiasComoHechos(periodo, true);
    }

    private List<Hecho> guardiasComoHechos(Periodo periodo, boolean soloConHoras) {
        return tableroService.listarGuardiasParaMetricas(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(g -> g.inicio() != null && (!soloConHoras || g.horas() > 0))
                .map(g -> {
                    Map<String, Valor> valores = valoresDeFecha(g.inicio());
                    // El código (usuario) solo agrupa; a la IA le llega la etiqueta: nombre y apellido.
                    valores.put("persona", g.usuario() == null ? new Valor("~", "SIN_DATO", "Sin dato")
                            : new Valor(g.persona(), g.usuario(), g.persona()));
                    valores.put("tipo_guardia", valorDe(g.tipo(), ETIQUETA_TIPO_GUARDIA));
                    valores.put("rol", valorDe(g.rol(), ETIQUETA_ROL_PERSONAL));
                    valores.put("turno", valorDe(g.turno(), ETIQUETA_TURNO));
                    valores.put("movil", movilDeGuardia(g.movil()));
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
                    valores.put("prioridad", valorDe(r.prioridad(), ETIQUETA_PRIORIDAD_REPOSICION));
                    if (r.movil() != null && !r.movil().isBlank()) valores.put("movil", valorLibre(r.movil(), null));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    private List<Hecho> hechosFlota() {
        List<Hecho> hechos = new ArrayList<>();
        // Cada estado en cero, para que la tabla por estado muestre también los que no tienen móviles.
        ETIQUETA_ESTADO_MOVIL.keySet().forEach(estado ->
                hechos.add(new Hecho(Map.of("estado", valorDe(estado, ETIQUETA_ESTADO_MOVIL)), 0)));
        for (com.sigem.backend.model.Movil m : movilService.listarTodos()) {
            Map<String, Valor> valores = new LinkedHashMap<>();
            valores.put("estado", valorDe(m.getEstadoMovil() == null ? null : m.getEstadoMovil().name(), ETIQUETA_ESTADO_MOVIL));
            valores.put("tipo_movil", valorDe(m.getTipoMovil() == null ? null : m.getTipoMovil().name(), ETIQUETA_TIPO_MOVIL));
            valores.put("base", valorLibre(m.getBaseOperativa(), "Sin base asignada"));
            hechos.add(new Hecho(valores, 1));
        }
        return hechos;
    }

    private List<Hecho> hechosTiempoRespuesta(Periodo periodo) {
        return hechosTiemposIncidentes(periodo, false);
    }

    private List<Hecho> hechosDuracion(Periodo periodo) {
        return hechosTiemposIncidentes(periodo, true);
    }

    /** Un hecho por incidente con los minutos de respuesta (asignación a llegada) o de duración (a cierre). */
    private List<Hecho> hechosTiemposIncidentes(Periodo periodo, boolean duracion) {
        List<Hecho> hechos = new ArrayList<>();
        for (DatosMetricasIaService.TiempoIncidenteParaMetricas t
                : datos.listarTiemposIncidentes(inicioUtc(periodo), finExclusivoUtc(periodo))) {
            LocalDateTime fin = duracion ? ("FINALIZADO".equals(t.estado()) ? t.cierre() : null) : t.llegada();
            if (t.asignacion() == null || fin == null || fin.isBefore(t.asignacion())) continue;
            Map<String, Valor> valores = valoresDeFecha(t.asignacion());
            valores.put("prioridad", valorDe(t.prioridad(), ETIQUETA_PRIORIDAD));
            if (t.movil() != null && !t.movil().isBlank()) {
                valores.put("movil", valorLibre(t.movil(), null));
                valores.put("base", valorLibre(t.base(), "Sin base asignada"));
            }
            hechos.add(new Hecho(valores, java.time.Duration.between(t.asignacion(), fin).toMinutes()));
        }
        return hechos;
    }

    /** Un hecho por pedido gestionado con los minutos hasta su última gestión (se muestran en horas). */
    private List<Hecho> hechosAtencionReposiciones(Periodo periodo) {
        List<Hecho> hechos = new ArrayList<>();
        for (DatosMetricasIaService.GestionReposicionParaMetricas r
                : datos.listarGestionReposiciones(inicioUtc(periodo), finExclusivoUtc(periodo))) {
            // Solo pedidos de móviles: al reabastecer una solicitud interna no se actualiza la última gestión.
            if (r.interna() || r.pedido() == null || r.gestion() == null || !REPOSICIONES_GESTIONADAS.contains(r.estado())
                    || r.gestion().isBefore(r.pedido())) continue;
            Map<String, Valor> valores = valoresDeFecha(r.pedido());
            valoresDeReposicion(valores, r.estado(), r.interna(), r.movil(), r.prioridad());
            hechos.add(new Hecho(valores, java.time.Duration.between(r.pedido(), r.gestion()).toMinutes()));
        }
        return hechos;
    }

    /** Un hecho por ítem de un pedido gestionado: unidades entregadas sobre unidades pedidas. */
    private List<Hecho> hechosCumplimiento(Periodo periodo) {
        List<Hecho> hechos = new ArrayList<>();
        for (DatosMetricasIaService.ItemReposicionParaMetricas i
                : datos.listarItemsReposicion(inicioUtc(periodo), finExclusivoUtc(periodo))) {
            if (i.pedido() == null || i.solicitada() <= 0 || !REPOSICIONES_GESTIONADAS.contains(i.estado())) continue;
            Map<String, Valor> valores = valoresDeFecha(i.pedido());
            valoresDeReposicion(valores, i.estado(), i.interna(), i.movil(), i.prioridad());
            valores.put("categoria", valorDe(i.categoria(), ETIQUETA_CATEGORIA_INSUMO));
            hechos.add(new Hecho(valores, Math.max(i.entregada(), 0), i.solicitada()));
        }
        return hechos;
    }

    private static void valoresDeReposicion(Map<String, Valor> valores, String estado, boolean interna, String movil,
                                            String prioridad) {
        valores.put("estado", valorDe(estado, ETIQUETA_ESTADO_REPOSICION));
        valores.put("tipo_solicitud", valorDe(interna ? "INTERNA" : "MOVIL", ETIQUETA_TIPO_SOLICITUD));
        valores.put("prioridad", valorDe(prioridad, ETIQUETA_PRIORIDAD_REPOSICION));
        if (movil != null && !movil.isBlank()) valores.put("movil", valorLibre(movil, null));
    }

    /** Por cada móvil e insumo de su stock estándar, las unidades que faltan (0 si está completo o sobra). */
    private List<Hecho> hechosFaltantesStock() {
        Map<String, Integer> actual = new LinkedHashMap<>();
        datos.listarInventarioMoviles().forEach(i -> actual.merge(i.movilId() + "|" + i.insumoId(), i.actual(), Integer::sum));
        List<DatosMetricasIaService.EstandarParaMetricas> estandar = datos.listarStockEstandar();
        List<Hecho> hechos = new ArrayList<>();
        for (com.sigem.backend.model.Movil m : movilService.listarTodos()) {
            if (m.getTipoMovil() == null || m.getNumeroInterno() == null) continue;
            for (DatosMetricasIaService.EstandarParaMetricas e : estandar) {
                if (!m.getTipoMovil().name().equals(e.tipoMovil())) continue;
                int falta = Math.max(e.recomendada() - actual.getOrDefault(m.getId() + "|" + e.insumoId(), 0), 0);
                if (falta == 0) continue;
                Map<String, Valor> valores = new LinkedHashMap<>();
                valores.put("movil", valorLibre(m.getNumeroInterno(), null));
                valores.put("insumo", valorLibre(e.insumo(), "Sin dato"));
                valores.put("categoria", valorDe(e.categoria(), ETIQUETA_CATEGORIA_INSUMO));
                valores.put("tipo_movil", valorDe(e.tipoMovil(), ETIQUETA_TIPO_MOVIL));
                hechos.add(new Hecho(valores, falta));
            }
        }
        return hechos;
    }

    private List<Hecho> hechosGuardiasActivas() {
        return datos.listarGuardiasActivas().stream()
                .map(g -> {
                    Map<String, Valor> valores = new LinkedHashMap<>();
                    valores.put("tipo_guardia", valorDe(g.tipo(), ETIQUETA_TIPO_GUARDIA));
                    valores.put("turno", valorDe(g.turno(), ETIQUETA_TURNO));
                    if (g.movil() != null && !g.movil().isBlank()) valores.put("movil", valorLibre(g.movil(), null));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    private List<Hecho> hechosEquiposAsignados() {
        return datos.listarEquiposAsignados().stream()
                .filter(e -> e.movil() != null && !e.movil().isBlank())
                .map(e -> {
                    Map<String, Valor> valores = new LinkedHashMap<>();
                    valores.put("movil", valorLibre(e.movil(), null));
                    valores.put("tipo_equipo", ETIQUETA_TIPO_EQUIPO.containsKey(e.tipo())
                            ? valorDe(e.tipo(), ETIQUETA_TIPO_EQUIPO) : valorLibre(e.tipoNombre(), "Sin dato"));
                    valores.put("estado", valorDe(e.estado(), ETIQUETA_ESTADO_EQUIPO));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    /** Un hecho por móvil con su kilometraje actual o sus años de antigüedad (para promediar). */
    private List<Hecho> hechosMoviles(boolean kilometraje) {
        int anioActual = LocalDate.now(clock.withZone(RelojConfig.ZONA_NEGOCIO)).getYear();
        List<Hecho> hechos = new ArrayList<>();
        for (com.sigem.backend.model.Movil m : movilService.listarTodos()) {
            Integer km = m.getKilometrajeActual() != null ? m.getKilometrajeActual() : m.getKilometraje();
            Integer valor = kilometraje ? km : (m.getAnio() == null ? null : Math.max(anioActual - m.getAnio(), 0));
            if (valor == null || m.getNumeroInterno() == null) continue;
            Map<String, Valor> valores = new LinkedHashMap<>();
            valores.put("movil", valorLibre(m.getNumeroInterno(), null));
            valores.put("tipo_movil", valorDe(m.getTipoMovil() == null ? null : m.getTipoMovil().name(), ETIQUETA_TIPO_MOVIL));
            valores.put("base", valorLibre(m.getBaseOperativa(), "Sin base asignada"));
            valores.put("estado", valorDe(m.getEstadoMovil() == null ? null : m.getEstadoMovil().name(), ETIQUETA_ESTADO_MOVIL));
            hechos.add(new Hecho(valores, valor));
        }
        return hechos;
    }

    private List<Hecho> hechosConsumoConMovil(Periodo periodo) {
        return hechosConsumo(periodo).stream().filter(h -> h.valores().containsKey("movil")).toList();
    }

    private List<Hecho> hechosCierresGuardia(Periodo periodo) {
        return datos.listarCierresDeGuardia(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(g -> g.inicio() != null)
                .map(g -> {
                    String cierre = "ACTIVA".equals(g.estado()) ? "EN_CURSO" : g.cierreAutomatico() ? "AUTOMATICA" : "MANUAL";
                    Map<String, Valor> valores = valoresDeFecha(g.inicio());
                    valores.put("cierre", valorDe(cierre, ETIQUETA_CIERRE_GUARDIA));
                    valores.put("excedida", valorDe(g.turnoExcedido() ? "SI" : "NO", ETIQUETA_EXCEDIDA));
                    valores.put("movil", movilDeGuardia(g.movil()));
                    valores.put("tipo_guardia", valorDe(g.tipo(), ETIQUETA_TIPO_GUARDIA));
                    valores.put("turno", valorDe(g.turno(), ETIQUETA_TURNO));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    private List<Hecho> hechosStockPorInsumo() {
        return datos.listarStockPorInsumo().stream()
                .filter(s -> s.insumo() != null && !s.insumo().isBlank())
                .map(s -> {
                    String situacion = s.actual() <= 0 ? "SIN_STOCK" : s.actual() <= s.minimo() ? "BAJO_MINIMO" : "SUFICIENTE";
                    String nombre = s.insumo().trim();
                    Map<String, Valor> valores = new LinkedHashMap<>();
                    valores.put("insumo", new Valor(nombre, nombre, nombre + " (mínimo " + s.minimo() + ")"));
                    valores.put("situacion_stock", valorDe(situacion, ETIQUETA_SITUACION_STOCK));
                    valores.put("categoria", valorDe(s.categoria(), ETIQUETA_CATEGORIA_INSUMO));
                    return new Hecho(valores, Math.max(s.actual(), 0));
                })
                .toList();
    }

    private List<Hecho> hechosMovimientos(Periodo periodo) {
        return datos.listarMovimientosDeposito(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(m -> m.fecha() != null && ETIQUETA_TIPO_MOVIMIENTO.containsKey(m.tipo()) && m.cantidad() != 0)
                .map(m -> {
                    Map<String, Valor> valores = valoresDeFecha(m.fecha());
                    valores.put("tipo_movimiento", valorDe(m.tipo(), ETIQUETA_TIPO_MOVIMIENTO));
                    valores.put("categoria", valorDe(m.categoria(), ETIQUETA_CATEGORIA_INSUMO));
                    return new Hecho(valores, Math.abs(m.cantidad()));
                })
                .toList();
    }

    private List<Hecho> hechosAsignaciones(Periodo periodo) {
        return datos.listarAsignaciones(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(a -> a.fecha() != null)
                .map(a -> {
                    Map<String, Valor> valores = valoresDeFecha(a.fecha());
                    valores.put("tipo_asignacion", valorDe(a.tipo(), ETIQUETA_TIPO_ASIGNACION));
                    valores.put("movil", valorLibre(a.movil(), "Sin móvil"));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    private List<Hecho> hechosControles(Periodo periodo) {
        return datos.listarControles(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(c -> c.fecha() != null)
                .map(c -> {
                    Map<String, Valor> valores = valoresDeFecha(c.fecha());
                    valores.put("resultado", valorDe(c.resultado(), ETIQUETA_RESULTADO_CONTROL));
                    valores.put("movil", valorLibre(c.movil(), "Sin móvil"));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    private List<Hecho> hechosFaltantes(Periodo periodo) {
        return datos.listarControles(inicioUtc(periodo), finExclusivoUtc(periodo)).stream()
                .filter(c -> c.fecha() != null && c.movil() != null && !c.movil().isBlank())
                .map(c -> {
                    Map<String, Valor> valores = valoresDeFecha(c.fecha());
                    valores.put("movil", valorLibre(c.movil(), null));
                    return new Hecho(valores, Math.max(c.faltantes(), 0));
                })
                .toList();
    }

    private List<Hecho> hechosMantenimientos(Periodo periodo) {
        return datos.listarMantenimientos(periodo.desde(), periodo.hasta()).stream()
                .filter(m -> m.fecha() != null)
                .map(m -> {
                    Map<String, Valor> valores = valoresDeDia(m.fecha());
                    valores.put("tipo_mantenimiento", valorDe(m.tipo(), ETIQUETA_TIPO_MANTENIMIENTO));
                    valores.put("tipo_equipo", ETIQUETA_TIPO_EQUIPO.containsKey(m.tipoEquipo())
                            ? valorDe(m.tipoEquipo(), ETIQUETA_TIPO_EQUIPO) : valorLibre(m.tipoEquipo(), "Sin dato"));
                    return new Hecho(valores, 1);
                })
                .toList();
    }

    private List<Hecho> hechosEquipos() {
        return tableroService.listarEquiposParaMetricas().stream()
                .map(e -> new Hecho(Map.of(
                        "estado", valorDe(e.estado(), ETIQUETA_ESTADO_EQUIPO),
                        "tipo_equipo", valorDe(e.tipo(), ETIQUETA_TIPO_EQUIPO)), 1))
                .toList();
    }

    /** El móvil de una guardia; las centrales no tienen y van juntas, para que las filas sumen el total. */
    private static Valor movilDeGuardia(String movil) {
        return movil == null || movil.isBlank()
                ? new Valor("~", "SIN_MOVIL", "Sin móvil (guardia central)") : valorLibre(movil, null);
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

    /** Pares dimensión, valores admitidos; un par con dimensión null se ignora. */
    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, String>> filtros(Object... pares) {
        Map<String, Map<String, String>> filtros = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pares.length; i += 2) {
            if (pares[i] != null) filtros.put((String) pares[i], (Map<String, String>) pares[i + 1]);
        }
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
