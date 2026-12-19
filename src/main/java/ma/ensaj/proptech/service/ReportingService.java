package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.IndicateursResponse;
import ma.ensaj.proptech.dto.response.IndicateursResponse.LigneBien;
import ma.ensaj.proptech.dto.response.IndicateursResponse.SerieMensuelle;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.Intervention;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.repository.jpa.VersionContratRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/**
 * Service métier F7 — Calcul des indicateurs de reporting (loyers attendus, revenus confirmés,
 * impayés, taux d'occupation/vacance, coûts de maintenance et séries mensuelles).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportingService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final List<StatutContrat> STATUTS_LOYER = List.of(
        StatutContrat.ACTIF, StatutContrat.TERMINE, StatutContrat.RESILIE
    );

    private final UtilisateurCourant utilisateurCourant;
    private final BienRepository bienRepository;
    private final EcheanceRepository echeanceRepository;
    private final PaiementRepository paiementRepository;
    private final VersionContratRepository versionContratRepository;
    private final InterventionRepository interventionRepository;

    private static final class Cumul {
        BigDecimal attendu = ZERO;
        BigDecimal confirme = ZERO;
        BigDecimal impaye = ZERO;
        BigDecimal cout = ZERO;
    }

    public IndicateursResponse indicateurs(String email, LocalDate debut, LocalDate fin) {
        Utilisateur utilisateur = utilisateurCourant.exigerRolePourEmail(email, "PROPRIETAIRE", "GESTIONNAIRE");
        Long proprietaireId = "PROPRIETAIRE".equals(utilisateur.getRole().getNom()) ? utilisateur.getId() : null;

        LocalDate aujourdhui = LocalDate.now();
        LocalDate d = debut != null ? debut : LocalDate.of(aujourdhui.getYear(), 1, 1);
        LocalDate f = fin != null ? fin : LocalDate.of(aujourdhui.getYear(), 12, 31);

        if (d.isAfter(f)) {
            throw new IllegalArgumentException("La date de début doit précéder la date de fin.");
        }

        List<Bien> biens = bienRepository.findPourReporting(proprietaireId);
        List<Echeance> echeances = echeanceRepository.findPourReporting(proprietaireId, d, f, STATUTS_LOYER);
        List<Paiement> paiements = paiementRepository.findPourReporting(proprietaireId, d, f, STATUTS_LOYER);
        Set<Long> biensOccupes = new HashSet<>(versionContratRepository.findBiensOccupesIds(
            proprietaireId, d, f, STATUTS_LOYER, StatutVersionContrat.VALIDEE
        ));
        List<Intervention> interventions = interventionRepository.findPourReporting(proprietaireId);

        return calculerIndicateurs(biens, echeances, paiements, biensOccupes, interventions, d, f, aujourdhui);
    }

    public IndicateursResponse calculerIndicateurs(
            List<Bien> biens,
            List<Echeance> echeances,
            List<Paiement> paiements,
            Set<Long> biensOccupes,
            List<Intervention> interventions,
            LocalDate debut,
            LocalDate fin,
            LocalDate aujourdhui) {

        Map<Long, Cumul> parBien = new LinkedHashMap<>();
        for (Bien bien : biens) {
            parBien.put(bien.getId(), new Cumul());
        }

        Map<String, Cumul> parMois = initialiserMois(debut, fin);

        // Regrouper les paiements par identifiant d'échéance.
        Map<Long, List<Paiement>> paiementsParEcheance = new HashMap<>();
        for (Paiement p : paiements) {
            Long echeanceId = p.getEcheance().getId();
            List<Paiement> groupe = paiementsParEcheance.get(echeanceId);
            if (groupe == null) {
                groupe = new ArrayList<>();
                paiementsParEcheance.put(echeanceId, groupe);
            }
            groupe.add(p);
        }

        BigDecimal attenduTotal = ZERO;
        BigDecimal confirmeTotal = ZERO;
        BigDecimal impayesTotal = ZERO;
        long nbEnRetard = 0;

        for (Echeance e : echeances) {
            List<Paiement> paiementsEcheance = paiementsParEcheance.getOrDefault(e.getId(), List.of());
            BigDecimal recu = PaiementService.calculerTotalConfirme(paiementsEcheance);
            BigDecimal impaye = ZERO;

            if (PaiementService.estEnRetard(e.getDateLimite(), e.getMontant(), paiementsEcheance, aujourdhui)) {
                impaye = PaiementService.calculerSoldeRestant(e.getMontant(), paiementsEcheance);
                nbEnRetard++;
            }

            attenduTotal = attenduTotal.add(e.getMontant());
            confirmeTotal = confirmeTotal.add(recu);
            impayesTotal = impayesTotal.add(impaye);

            Cumul cumulBien = parBien.get(e.getContrat().getBien().getId());
            if (cumulBien != null) {
                cumulBien.attendu = cumulBien.attendu.add(e.getMontant());
                cumulBien.confirme = cumulBien.confirme.add(recu);
                cumulBien.impaye = cumulBien.impaye.add(impaye);
            }

            String mois = (e.getPeriode() != null && !e.getPeriode().isBlank())
                ? e.getPeriode()
                : YearMonth.from(e.getDateLimite()).toString();
            Cumul cumulMois = obtenirOuCreerCumul(parMois, mois);
            cumulMois.attendu = cumulMois.attendu.add(e.getMontant());
            cumulMois.confirme = cumulMois.confirme.add(recu);
            cumulMois.impaye = cumulMois.impaye.add(impaye);
        }

        long nbInterventions = 0;
        long nbCloturees = 0;
        BigDecimal coutTotal = ZERO;

        for (Intervention i : interventions) {
            nbInterventions++;
            if (Intervention.CLOTUREE.equals(i.getStatut())) {
                nbCloturees++;
            }
            if (estCoutComptabilise(i, debut, fin)) {
                coutTotal = coutTotal.add(i.getCout());

                Cumul cumulBien = parBien.get(i.getIncident().getBien().getId());
                if (cumulBien != null) {
                    cumulBien.cout = cumulBien.cout.add(i.getCout());
                }

                String mois = YearMonth.from(i.getDateFin()).toString();
                Cumul cumulMois = obtenirOuCreerCumul(parMois, mois);
                cumulMois.cout = cumulMois.cout.add(i.getCout());
            }
        }

        int nbBiens = biens.size();
        int nbOccupes = 0;
        List<LigneBien> lignes = new ArrayList<>();
        for (Bien bien : biens) {
            boolean occupe = biensOccupes.contains(bien.getId());
            if (occupe) {
                nbOccupes++;
            }
            Cumul c = parBien.get(bien.getId());
            lignes.add(new LigneBien(
                bien.getReference(), bien.getAdresse(), occupe,
                arrondi(c.attendu), arrondi(c.confirme), arrondi(c.impaye), arrondi(c.cout)
            ));
        }

        int tauxOccupation = nbBiens == 0 ? 0 : Math.round(100f * nbOccupes / nbBiens);
        int tauxVacance = nbBiens == 0 ? 0 : 100 - tauxOccupation;

        List<SerieMensuelle> series = new ArrayList<>();
        for (Map.Entry<String, Cumul> entry : parMois.entrySet()) {
            Cumul c = entry.getValue();
            series.add(new SerieMensuelle(
                entry.getKey(), arrondi(c.attendu), arrondi(c.confirme), arrondi(c.impaye), arrondi(c.cout)
            ));
        }

        return new IndicateursResponse(
            debut, fin, aujourdhui,
            arrondi(attenduTotal), arrondi(confirmeTotal), arrondi(impayesTotal), nbEnRetard,
            arrondi(confirmeTotal.subtract(coutTotal)),
            nbBiens, nbOccupes, nbBiens - nbOccupes, tauxOccupation, tauxVacance,
            nbInterventions, nbCloturees, arrondi(coutTotal),
            lignes, series
        );
    }

    private Cumul obtenirOuCreerCumul(Map<String, Cumul> map, String mois) {
        Cumul cumul = map.get(mois);
        if (cumul == null) {
            cumul = new Cumul();
            map.put(mois, cumul);
        }
        return cumul;
    }

    private Map<String, Cumul> initialiserMois(LocalDate debut, LocalDate fin) {
        Map<String, Cumul> parMois = new TreeMap<>();
        if (debut == null || fin == null || debut.isAfter(fin)) {
            return parMois;
        }
        YearMonth courant = YearMonth.from(debut);
        YearMonth finMois = YearMonth.from(fin);
        if (ChronoUnit.MONTHS.between(courant, finMois) + 1 <= 24) {
            while (!courant.isAfter(finMois)) {
                parMois.put(courant.toString(), new Cumul());
                courant = courant.plusMonths(1);
            }
        }
        return parMois;
    }

    private boolean estCoutComptabilise(Intervention i, LocalDate debut, LocalDate fin) {
        boolean terminee = Intervention.TERMINEE.equals(i.getStatut()) || Intervention.CLOTUREE.equals(i.getStatut());
        return terminee && i.getCout() != null && i.getDateFin() != null
            && !i.getDateFin().isBefore(debut) && !i.getDateFin().isAfter(fin);
    }

    private BigDecimal arrondi(BigDecimal valeur) {
        return valeur.setScale(2, RoundingMode.HALF_UP);
    }
}
