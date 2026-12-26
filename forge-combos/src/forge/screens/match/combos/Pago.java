package forge.screens.match.combos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Explica con qué fuentes pagar cada paso de una línea abierta: reparte el maná de la foto (cada unidad con su origen)
 * entre los pasos, en orden, pagando primero los colores con las fuentes menos flexibles.
 */
public final class Pago {
    private Pago() {}

    /** Rellena l.pago (uno por paso de la ruta) y l.antes. No hace nada si la foto no sabe el origen del maná. */
    public static void planear(Estado e, Linea l) {
        l.pago.clear();
        l.antes.clear();
        if (!l.abierta || e.unidades.isEmpty() || e.origen.size() != e.unidades.size()) return;
        if (l.costePaso.isEmpty() || l.costePaso.size() > l.pasos.size()) return;
        List<String> u = new ArrayList<>();
        for (String x : e.unidades) u.add(x.startsWith("=") && x.length() > 2 ? x.substring(2) : x);
        List<String> o = new ArrayList<>(e.origen);
        l.antes.addAll(e.preparar);
        for (int i = 0; i < l.costePaso.size(); i++) {
            int coste = l.costePaso.get(i);
            String pips = i < l.pipsPaso.size() ? l.pipsPaso.get(i) : "";
            if (coste < 0) {
                // el paso da maná (Ashnod's Altar, Food Chain): queda para los siguientes
                for (int k = 0; k < -coste; k++) { u.add("WUBRG"); o.add("el maná del paso " + (i + 1)); }
                l.pago.add("");
                continue;
            }
            if (coste == 0) { l.pago.add(""); continue; }
            StringBuilder luego = new StringBuilder(); // colores que piden los pasos siguientes: no gastarlos aquí
            for (int k = i + 1; k < l.pipsPaso.size(); k++) luego.append(l.pipsPaso.get(k));
            Map<String, StringBuilder> usado = new LinkedHashMap<>();
            boolean ok = true;
            for (char p : pips.toCharArray()) {
                int mejor = -1;
                for (int k = 0; k < u.size(); k++) {
                    if (u.get(k).indexOf(p) >= 0 && (mejor < 0 || peso(u.get(k), luego) < peso(u.get(mejor), luego))) mejor = k;
                }
                if (mejor < 0) { ok = false; break; }
                gastar(u, o, mejor, String.valueOf(p), usado);
            }
            int generico = Math.max(0, coste - pips.length());
            for (int n = 0; ok && n < generico; n++) {
                if (u.isEmpty()) { ok = false; break; }
                int menos = 0;
                for (int k = 1; k < u.size(); k++) if (peso(u.get(k), luego) < peso(u.get(menos), luego)) menos = k;
                String col = u.get(menos);
                gastar(u, o, menos, col.length() == 1 ? col : "1", usado);
            }
            if (!ok) {
                // el orden real puede ser otro (el maná que dan los pasos llega antes): no se explica el resto
                l.pago.add("paga con lo que te quede");
                for (int k = i + 1; k < l.costePaso.size(); k++) l.pago.add("");
                return;
            }
            StringBuilder sb = new StringBuilder("Paga ").append(coste).append(" así: ");
            boolean primero = true;
            for (Map.Entry<String, StringBuilder> x : usado.entrySet()) {
                if (!primero) sb.append("; ");
                sb.append(x.getValue()).append(" de ").append(x.getKey());
                primero = false;
            }
            l.pago.add(sb.toString());
        }
    }

    /**
     * Qué tanto conviene guardar esta unidad: el incoloro se gasta primero, luego las de un color, y al final las que dan
     * un color que piden los pasos siguientes.
     */
    private static int peso(String u, CharSequence luego) {
        int util = 0;
        for (int i = 0; i < luego.length(); i++) if (u.indexOf(luego.charAt(i)) >= 0) { util = 10; break; }
        return util + (u.equals("C") ? 0 : u.length());
    }

    private static void gastar(List<String> u, List<String> o, int k, String como, Map<String, StringBuilder> usado) {
        String quien = o.get(k);
        StringBuilder sb = usado.get(quien);
        if (sb == null) { sb = new StringBuilder(); usado.put(quien, sb); } else sb.append('+');
        sb.append(como);
        u.remove(k);
        o.remove(k);
    }
}
