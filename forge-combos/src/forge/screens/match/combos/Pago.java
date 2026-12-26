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
        u.addAll(e.unidades); // "=aWUBRG": grupo de un solo color (Lion's Eye Diamond): al elegir uno, el resto del grupo es de ese color
        List<String> o = new ArrayList<>(e.origen);
        List<Integer> costes = new ArrayList<>(l.costePaso);
        // una carta de la mano contada como maná que la ruta usa para otra cosa (Summoner's Pact de tutor): su maná no está,
        // y el paso que la usa ya pedía ese maná de más
        for (String c : l.usa) {
            if (!e.rapidasMano.contains(c)) continue;
            int quitadas = 0;
            for (int k = o.size() - 1; k >= 0; k--) if (o.get(k).startsWith(c)) { o.remove(k); u.remove(k); quitadas++; }
            String corto = MotorCombos.corto(c);
            for (int i = 0; i < costes.size() && quitadas > 0; i++) {
                if (!l.pasos.get(i).contains(corto)) continue;
                int baja = Math.min(quitadas, Math.max(0, costes.get(i)));
                costes.set(i, costes.get(i) - baja);
                break;
            }
        }
        for (String a : e.preparar) {
            boolean deUsada = false;
            for (String c : l.usa) if (e.rapidasMano.contains(c) && a.startsWith("Lanza " + c + " ")) deUsada = true;
            if (!deUsada) l.antes.add(a);
        }
        List<String> salida = new ArrayList<>();
        int[] presupuesto = {20000};
        if (!resolver(l, costes, 0, u, o, false, salida, presupuesto)) {
            // no se encontró un reparto (o el orden real es otro): explica lo que el voraz sí pudo
            salida.clear();
            voraz(l, costes, u, o, salida);
        }
        l.pago.addAll(salida);
    }

    /** Busca un reparto que pague todos los pasos: prueba qué fuente paga cada color (con vuelta atrás). */
    private static boolean resolver(Linea l, List<Integer> costes, int i, List<String> u, List<String> o, boolean ledRoto,
                                    List<String> salida, int[] presupuesto) {
        if (i >= costes.size()) return true;
        if (--presupuesto[0] < 0) return false;
        int coste = costes.get(i);
        String pips = i < l.pipsPaso.size() ? l.pipsPaso.get(i) : "";
        if (coste <= 0) {
            List<String> u2 = new ArrayList<>(u), o2 = new ArrayList<>(o);
            if (coste < 0) darMana(l, i, -coste, u2, o2);
            salida.add("");
            if (resolver(l, costes, i + 1, u2, o2, ledRoto, salida, presupuesto)) return true;
            salida.remove(salida.size() - 1);
            return false;
        }
        StringBuilder luego = new StringBuilder();
        for (int k = i + 1; k < l.pipsPaso.size(); k++) luego.append(l.pipsPaso.get(k));
        return pagarPips(l, costes, i, pips, 0, u, o, new LinkedHashMap<>(), ledRoto, salida, presupuesto, luego);
    }

    private static boolean pagarPips(Linea l, List<Integer> costes, int i, String pips, int p, List<String> u, List<String> o,
                                     Map<String, StringBuilder> usado, boolean ledRoto, List<String> salida, int[] presupuesto, CharSequence luego) {
        if (p < pips.length()) {
            char c = pips.charAt(p);
            // candidatos: una unidad por cada (origen, unidad) distinta, de la menos útil a la más útil
            List<Integer> cand = new ArrayList<>();
            java.util.Set<String> vistos = new java.util.HashSet<>();
            for (int k = 0; k < u.size(); k++) if (u.get(k).indexOf(c) >= 0 && vistos.add(o.get(k) + "|" + u.get(k))) cand.add(k);
            cand.sort(java.util.Comparator.comparingInt(k -> peso(u.get(k), luego)));
            for (int k : cand) {
                if (presupuesto[0] < 0) return false;
                List<String> u2 = new ArrayList<>(u), o2 = new ArrayList<>(o);
                Map<String, StringBuilder> us2 = copia(usado);
                gastar(u2, o2, k, String.valueOf(c), us2);
                if (pagarPips(l, costes, i, pips, p + 1, u2, o2, us2, ledRoto, salida, presupuesto, luego)) return true;
            }
            return false;
        }
        List<String> u2 = new ArrayList<>(u), o2 = new ArrayList<>(o);
        Map<String, StringBuilder> us2 = copia(usado);
        int generico = Math.max(0, costes.get(i) - pips.length());
        for (int n = 0; n < generico; n++) {
            if (u2.isEmpty()) return false;
            int menos = 0;
            for (int k = 1; k < u2.size(); k++) if (peso(u2.get(k), luego) < peso(u2.get(menos), luego)) menos = k;
            String col = u2.get(menos);
            gastar(u2, o2, menos, col.length() == 1 ? col : "1", us2);
        }
        boolean[] roto = {ledRoto};
        salida.add(texto(costes.get(i), us2, roto));
        if (resolver(l, costes, i + 1, u2, o2, roto[0], salida, presupuesto)) return true;
        salida.remove(salida.size() - 1);
        return false;
    }

    /** Lo de antes: paga cada paso con lo menos útil, sin vuelta atrás; si un paso no se puede, deja ese y los demás en blanco. */
    private static void voraz(Linea l, List<Integer> costes, List<String> u, List<String> o, List<String> salida) {
        boolean[] roto = {false};
        for (int i = 0; i < costes.size(); i++) {
            int coste = costes.get(i);
            String pips = i < l.pipsPaso.size() ? l.pipsPaso.get(i) : "";
            if (coste <= 0) { if (coste < 0) darMana(l, i, -coste, u, o); salida.add(""); continue; }
            StringBuilder luego = new StringBuilder();
            for (int k = i + 1; k < l.pipsPaso.size(); k++) luego.append(l.pipsPaso.get(k));
            Map<String, StringBuilder> usado = new LinkedHashMap<>();
            boolean ok = true;
            for (char p : pips.toCharArray()) {
                int mejor = -1;
                for (int k = 0; k < u.size(); k++) if (u.get(k).indexOf(p) >= 0 && (mejor < 0 || peso(u.get(k), luego) < peso(u.get(mejor), luego))) mejor = k;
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
            if (!ok) { while (salida.size() < costes.size()) salida.add(""); return; }
            salida.add(texto(coste, usado, roto));
        }
    }

    /** Un paso que da maná (Ashnod's Altar, Food Chain): queda para los siguientes. Un solo exilio de Food Chain da un solo color. */
    private static void darMana(Linea l, int i, int n, List<String> u, List<String> o) {
        String paso = l.pasos.get(i);
        boolean fc = paso.contains("Food Chain");
        String de = fc ? "el maná de Food Chain (paso " + (i + 1) + ")" : "lo que da el paso " + (i + 1);
        boolean unExilio = fc && paso.startsWith("Exilia a ") && !paso.substring(0, paso.indexOf(" con Food Chain") < 0 ? paso.length() : paso.indexOf(" con Food Chain")).contains(",");
        String unidad = unExilio ? "=" + (char) ('m' + i % 12) + "WUBRG" : "WUBRG";
        for (int k = 0; k < n; k++) { u.add(unidad); o.add(de); }
    }

    private static String texto(int coste, Map<String, StringBuilder> usado, boolean[] ledRoto) {
        StringBuilder sb = new StringBuilder("Paga ").append(coste).append(" así: ");
        boolean primero = true;
        for (Map.Entry<String, StringBuilder> x : usado.entrySet()) {
            if (!primero) sb.append("; ");
            sb.append(juntar(x.getValue().toString())).append(x.getKey().startsWith("el ") ? " del " + x.getKey().substring(3) : " de " + x.getKey());
            primero = false;
        }
        for (String quien : usado.keySet()) {
            if (!quien.startsWith("Lion's Eye Diamond") || ledRoto[0]) continue;
            ledRoto[0] = true;
            String col = usado.get(quien).toString().replaceAll("[^WUBRG]", "");
            sb.append(". Rompe Lion's Eye Diamond mientras pagas este hechizo (ya está en la pila, así no lo descartas): da 3")
                    .append(col.isEmpty() ? "" : " " + col.charAt(0))
                    .append(" de golpe y descartas el resto de la mano. Lo que sobre queda en tu reserva para lo siguiente");
        }
        return sb.toString();
    }

    private static Map<String, StringBuilder> copia(Map<String, StringBuilder> m) {
        Map<String, StringBuilder> c = new LinkedHashMap<>();
        for (Map.Entry<String, StringBuilder> x : m.entrySet()) c.put(x.getKey(), new StringBuilder(x.getValue()));
        return c;
    }

    /**
     * Qué tanto conviene guardar esta unidad: el incoloro se gasta primero, luego las de un color, y al final las que dan
     * un color que piden los pasos siguientes.
     */
    private static int peso(String u, CharSequence luego) {
        int util = 0;
        for (int i = 0; i < luego.length(); i++) if (u.indexOf(luego.charAt(i)) >= 0) { util = 10; break; }
        if (u.startsWith("=") && u.length() > 2) u = u.substring(2);
        return util + (u.equals("C") ? 0 : u.length());
    }

    /** "R+R+R+G" se lee mejor como "3 R + G", y "1+1+1" como "3". */
    static String juntar(String s) {
        java.util.LinkedHashMap<String, Integer> n = new java.util.LinkedHashMap<>();
        for (String t : s.split("\\+")) n.merge(t, 1, Integer::sum);
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> x : n.entrySet()) {
            if (sb.length() > 0) sb.append(" + ");
            if (x.getKey().equals("1")) sb.append(x.getValue());
            else sb.append(x.getValue() > 1 ? x.getValue() + " " : "").append(x.getKey());
        }
        return sb.toString();
    }

    private static void gastar(List<String> u, List<String> o, int k, String como, Map<String, StringBuilder> usado) {
        String quien = o.get(k);
        String unidad = u.get(k);
        if (unidad.startsWith("=") && unidad.length() > 2) {
            // un grupo de un solo color: si aquí paga un color, el resto del grupo es de ese color; si paga genérico, del primero
            String grupo = unidad.substring(0, 2);
            String color = como.length() == 1 && Character.isLetter(como.charAt(0)) ? como : unidad.substring(2, 3);
            if (como.equals("1") || como.length() > 1) como = color;
            for (int j = 0; j < u.size(); j++) if (j != k && u.get(j).startsWith(grupo)) u.set(j, grupo + color);
        }
        StringBuilder sb = usado.get(quien);
        if (sb == null) { sb = new StringBuilder(); usado.put(quien, sb); } else sb.append('+');
        sb.append(como);
        u.remove(k);
        o.remove(k);
    }
}
