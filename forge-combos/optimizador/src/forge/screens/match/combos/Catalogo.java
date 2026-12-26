package forge.screens.match.combos;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Los datos de cada carta (cartas.tsv, sacado de Scryfall con generar_cartas.py) para armar mazos fuera de Forge. */
class Catalogo {
    static class Info {
        String nombre, pips, tipos, prod, texto;
        int vm, fuerza;
        boolean legendaria;
        boolean tierra() { return tipos.contains("Land"); }
        boolean criatura() { return tipos.contains("Creature"); }
    }

    final Map<String, Info> cartas = new LinkedHashMap<>();

    Catalogo(String tsv) throws IOException {
        List<String> ls = Files.readAllLines(Paths.get(tsv), StandardCharsets.UTF_8);
        for (int i = 1; i < ls.size(); i++) {
            String[] p = ls.get(i).split("\t", -1);
            if (p.length < 8) continue;
            Info c = new Info();
            c.nombre = p[0]; c.pips = p[1]; c.vm = Integer.parseInt(p[2]); c.fuerza = Integer.parseInt(p[3]);
            c.tipos = p[4]; c.prod = p[5]; c.legendaria = p[6].equals("si"); c.texto = p[7];
            cartas.put(c.nombre, c);
        }
    }

    /** Una carta nueva (cada partida usa las suyas: el motor marca giradas y mareadas). */
    Carta carta(String n) {
        Info i = cartas.get(n);
        if (i == null) throw new IllegalArgumentException("no está en cartas.tsv: " + n);
        Carta c = new Carta(nombreForge(n));
        c.vm = i.vm; c.fuerza = i.fuerza; c.pips = i.pips; c.legendaria = i.legendaria;
        c.criatura = i.criatura(); c.tierra = i.tierra();
        c.artefacto = i.tipos.contains("Artifact"); c.encantamiento = i.tipos.contains("Enchantment");
        c.planeswalker = i.tipos.contains("Planeswalker");
        c.verde = i.tipos.contains("verde"); c.roja = i.tipos.contains("roja");
        boolean daMana = i.texto.contains("Add {") || i.texto.contains("Add one mana") || i.texto.contains("Add two mana")
                || i.texto.contains("Add three mana") || i.texto.contains("Add X mana") || (c.tierra && !i.prod.isEmpty());
        boolean gira = i.texto.contains("{T}: Add") || i.texto.contains("{T}, Pay 1 life: Add") || i.texto.contains("whenever enchanted");
        if (c.criatura && daMana && gira) c.daManaCriatura = true;
        if (!c.criatura && daMana && (c.tierra || c.artefacto || i.texto.toLowerCase().contains("enchanted"))) c.daMana = true;
        c.colores = colores(i);
        return c;
    }

    /** Forge llama a las de dos caras por su primera cara. */
    static String nombreForge(String n) {
        int k = n.indexOf(" // ");
        return k < 0 ? n : n.substring(0, k);
    }

    private static String colores(Info i) {
        String p = i.prod.replace("B", "").replace("U", "");
        if (i.prod.length() >= 5) return "WUBRG";
        if (p.isEmpty() && i.tierra()) {
            // fetchland: los colores de las tierras que busca (en Naya)
            StringBuilder sb = new StringBuilder();
            String t = i.texto;
            if (t.contains("Plains")) sb.append('W');
            if (t.contains("Mountain")) sb.append('R');
            if (t.contains("Forest")) sb.append('G');
            return sb.toString();
        }
        return p;
    }
}
