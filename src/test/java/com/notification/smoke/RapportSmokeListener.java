package com.notification.smoke;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Écrit le résultat de TOUS les tests (smoke et existants) dans des fichiers texte,
 * à la place de la sortie du terminal.
 *
 * Fichiers produits (dossier "smoke-reports/" à la racine du projet, modifiable avec
 * -Dsmoke.reports.dir=...) :
 *   - dernier-rapport.txt        : le rapport complet, toujours à jour ;
 *   - RAPPORT-AAAAMMJJ-HHMMSS.txt : copie horodatée, conservée pour l'historique ;
 *   - echecs.txt                 : uniquement les tests en échec, avec la trace complète.
 *
 * Branché automatiquement par le mécanisme ServiceLoader de JUnit (voir
 * src/test/resources/META-INF/services/org.junit.platform.launcher.TestExecutionListener).
 * Les résultats sont cumulés dans des champs statiques : si Maven Surefire lance JUnit
 * plusieurs fois dans la même JVM, le rapport reste complet (il est réécrit à chaque fin).
 */
public class RapportSmokeListener implements TestExecutionListener {

    private enum Etat { OK, ECHEC, ERREUR, IGNORE }

    private record Resultat(String classe, String methode, String libelle, Etat etat,
                            long millis, String message, String trace) {
    }

    private static final List<Resultat> RESULTATS = new CopyOnWriteArrayList<>();
    private static final Map<String, Instant> DEBUTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final LocalDateTime LANCEMENT = LocalDateTime.now(ZoneId.systemDefault());
    private static final DateTimeFormatter FORMAT_FICHIER = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final DateTimeFormatter FORMAT_LISIBLE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    @Override
    public void executionStarted(TestIdentifier id) {
        if (id.isTest()) {
            DEBUTS.put(id.getUniqueId(), Instant.now());
        }
    }

    @Override
    public void executionSkipped(TestIdentifier id, String raison) {
        if (id.isTest()) {
            RESULTATS.add(new Resultat(classe(id), methode(id), id.getDisplayName(), Etat.IGNORE, 0, raison, ""));
        } else if (id.isContainer() && classe(id) != null && !"".equals(classe(id))) {
            // Une classe entière ignorée (@Disabled) n'a pas de test enfant : on la signale quand même.
            RESULTATS.add(new Resultat(classe(id), "(classe entière)", id.getDisplayName(), Etat.IGNORE, 0, raison, ""));
        }
    }

    @Override
    public void executionFinished(TestIdentifier id, TestExecutionResult resultat) {
        boolean erreurDeConteneur = id.isContainer()
                && resultat.getStatus() != TestExecutionResult.Status.SUCCESSFUL;
        if (!id.isTest() && !erreurDeConteneur) {
            return;
        }
        Instant debut = DEBUTS.remove(id.getUniqueId());
        long millis = debut == null ? 0 : Duration.between(debut, Instant.now()).toMillis();

        Etat etat;
        String message = "";
        String trace = "";
        switch (resultat.getStatus()) {
            case SUCCESSFUL -> etat = Etat.OK;
            case ABORTED -> {
                etat = Etat.IGNORE;
                message = resultat.getThrowable().map(Throwable::getMessage).orElse("test interrompu");
            }
            default -> {
                Throwable t = resultat.getThrowable().orElse(null);
                etat = (t instanceof AssertionError) ? Etat.ECHEC : Etat.ERREUR;
                message = t == null ? "échec sans détail" : resume(t);
                trace = t == null ? "" : pileComplete(t);
            }
        }
        String methode = id.isTest() ? methode(id) : "(initialisation de la classe)";
        RESULTATS.add(new Resultat(classe(id), methode, id.getDisplayName(), etat, millis, message, trace));
    }

    @Override
    public void testPlanExecutionFinished(TestPlan plan) {
        try {
            Path dossier = Path.of(System.getProperty("smoke.reports.dir", "smoke-reports"));
            Files.createDirectories(dossier);

            String rapport = construireRapport();
            Files.writeString(dossier.resolve("dernier-rapport.txt"), rapport, StandardCharsets.UTF_8);
            Files.writeString(dossier.resolve("RAPPORT-" + FORMAT_FICHIER.format(LANCEMENT) + ".txt"),
                    rapport, StandardCharsets.UTF_8);
            Files.writeString(dossier.resolve("echecs.txt"), construireEchecs(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // Ne jamais faire échouer les tests à cause du rapport.
            System.err.println("[RapportSmokeListener] Impossible d'écrire le rapport : " + e);
        }
    }

    // ------------------------------------------------------------------ rapport

    private static String construireRapport() {
        List<Resultat> tous = new ArrayList<>(RESULTATS);
        Map<String, List<Resultat>> parClasse = new TreeMap<>();
        for (Resultat r : tous) {
            parClasse.computeIfAbsent(r.classe() == null ? "(inconnu)" : r.classe(), k -> new ArrayList<>()).add(r);
        }

        StringBuilder sb = new StringBuilder();
        String trait = "=".repeat(78);
        sb.append(trait).append('\n');
        sb.append("RAPPORT DES TESTS SMOKE - notification-service\n");
        sb.append("Lancé le : ").append(FORMAT_LISIBLE.format(LANCEMENT)).append('\n');
        sb.append(trait).append("\n\n");

        for (Map.Entry<String, List<Resultat>> e : parClasse.entrySet()) {
            long ok = e.getValue().stream().filter(r -> r.etat() == Etat.OK).count();
            sb.append("CLASSE ").append(e.getKey())
                    .append("  [").append(ok).append('/').append(e.getValue().size()).append(" OK]\n");
            for (Resultat r : e.getValue()) {
                sb.append(String.format("  [%-6s] %s  (%d ms)%n", r.etat(), r.methode(), r.millis()));
                if (!r.libelle().equals(r.methode()) && !r.libelle().equals(r.methode() + "()")) {
                    sb.append("           libellé : ").append(r.libelle()).append('\n');
                }
                if (r.etat() != Etat.OK && !r.message().isBlank()) {
                    sb.append("           raison  : ").append(r.message().replace("\n", "\n                     ")).append('\n');
                }
            }
            sb.append('\n');
        }

        long ok = compter(tous, Etat.OK);
        long echec = compter(tous, Etat.ECHEC);
        long erreur = compter(tous, Etat.ERREUR);
        long ignores = compter(tous, Etat.IGNORE);
        sb.append(trait).append('\n');
        sb.append("RESUME\n");
        sb.append("  Classes de test : ").append(parClasse.size()).append('\n');
        sb.append("  Tests exécutés  : ").append(tous.size() - ignores).append('\n');
        sb.append("  OK              : ").append(ok).append('\n');
        sb.append("  ECHEC           : ").append(echec).append("   (assertion non respectée)\n");
        sb.append("  ERREUR          : ").append(erreur).append("   (exception inattendue)\n");
        sb.append("  IGNORES         : ").append(ignores).append('\n');
        sb.append("  RESULTAT GLOBAL : ").append(echec + erreur == 0 ? "SUCCES" : "ECHEC").append('\n');
        sb.append(trait).append('\n');
        return sb.toString();
    }

    private static String construireEchecs() {
        StringBuilder sb = new StringBuilder();
        List<Resultat> ko = RESULTATS.stream()
                .filter(r -> r.etat() == Etat.ECHEC || r.etat() == Etat.ERREUR).toList();
        if (ko.isEmpty()) {
            return "Aucun test en échec.\n";
        }
        for (Resultat r : ko) {
            sb.append("-".repeat(78)).append('\n');
            sb.append(r.etat()).append(" : ").append(r.classe()).append('#').append(r.methode()).append('\n');
            sb.append("Raison : ").append(r.message()).append("\n\n");
            sb.append(r.trace()).append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ utilitaires

    private static long compter(List<Resultat> l, Etat etat) {
        return l.stream().filter(r -> r.etat() == etat).count();
    }

    private static String classe(TestIdentifier id) {
        return id.getSource()
                .filter(MethodSource.class::isInstance).map(s -> ((MethodSource) s).getClassName())
                .orElseGet(() -> id.getSource()
                        .filter(org.junit.platform.engine.support.descriptor.ClassSource.class::isInstance)
                        .map(s -> ((org.junit.platform.engine.support.descriptor.ClassSource) s).getClassName())
                        .orElse(null));
    }

    private static String methode(TestIdentifier id) {
        return id.getSource()
                .filter(MethodSource.class::isInstance)
                .map(s -> ((MethodSource) s).getMethodName())
                .orElse(id.getDisplayName());
    }

    private static String resume(Throwable t) {
        String m = t.getMessage();
        return t.getClass().getSimpleName() + (m == null ? "" : " : " + m);
    }

    private static String pileComplete(Throwable t) {
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }
}
