package ma.ensaj.proptech.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.BienLigneResponse;
import ma.ensaj.proptech.dto.response.BienResponse;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.entity.ContexteDocument;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.BusinessException;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.DocumentRepository;
import ma.ensaj.proptech.repository.jpa.EquipementRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

/** Lectures MVC pour les pages Patrimoine et le tableau de bord. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PatrimoineLectureService {

    public enum Statut { ACTIFS, ARCHIVES, TOUS }

    private final UtilisateurCourant utilisateurCourant;
    private final BienService bienService;
    private final BienRepository bienRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final AffectationAgentBienRepository affectationRepository;
    private final EquipementRepository equipementRepository;
    private final DocumentRepository documentRepository;

    public Page<BienLigneResponse> lister(Statut statut, Pageable page) {
        Utilisateur courant = utilisateurCourant.get();
        String role = courant.getRole().getNom();

        Boolean actif = null;
        if (statut == Statut.ACTIFS) {
            actif = true;
        } else if (statut == Statut.ARCHIVES) {
            actif = false;
        }

        Long proprietaireId = null;
        Long agentId = null;
        if ("PROPRIETAIRE".equals(role)) {
            proprietaireId = courant.getId();
        } else if ("AGENT".equals(role)) {
            agentId = courant.getId();
        } else if (!"GESTIONNAIRE".equals(role)) {
            throw new AccessDeniedException("Accès au patrimoine interdit.");
        }

        return bienRepository.findPourConsultation(actif, proprietaireId, agentId, page)
            .map(b -> new BienLigneResponse(BienService.toBienResponse(b), b.getProprietaire().getEmail()));
    }

    public BienResponse modifiable(Long id) {
        utilisateurCourant.verifierGestionnaire();
        BienResponse bien = bienService.findById(id);
        if (!bien.actif()) {
            throw BusinessException.conflict("Ce bien est archivé et ne peut plus être modifié.");
        }
        return bien;
    }

    public String proprietaire(Long bienId) {
        BienResponse bien = bienService.findById(bienId);
        return utilisateurRepository.findById(bien.proprietaireId()).orElseThrow().getEmail();
    }

    public List<UtilisateurResponse> eligibles(String role) {
        utilisateurCourant.verifierGestionnaire();
        if (!"PROPRIETAIRE".equals(role) && !"AGENT".equals(role)) {
            throw new IllegalArgumentException("Rôle invalide.");
        }
        List<UtilisateurResponse> resultats = new ArrayList<>();
        for (Utilisateur u : utilisateurRepository.findByRole_NomAndActifTrueOrderByEmailAsc(role)) {
            resultats.add(new UtilisateurResponse(u.getId(), u.getEmail(), u.isActif(), u.getRole().getNom()));
        }
        return resultats;
    }

    public Map<String, Long> statistiques() {
        Utilisateur courant = utilisateurCourant.get();
        String role = courant.getRole().getNom();

        Map<String, Long> stats = new LinkedHashMap<>();
        if ("GESTIONNAIRE".equals(role)) {
            stats.put("Biens actifs", bienRepository.countByActif(true));
            stats.put("Biens archivés", bienRepository.countByActif(false));
            stats.put("Propriétaires", utilisateurRepository.countByRole_Nom("PROPRIETAIRE"));
            stats.put("Agents", utilisateurRepository.countByRole_Nom("AGENT"));
            stats.put("Affectations actives", affectationRepository.countByActifTrue());
            stats.put("Équipements", equipementRepository.count());
            stats.put("Documents", documentRepository.countByContexte(ContexteDocument.BIEN));
        } else if ("PROPRIETAIRE".equals(role) || "AGENT".equals(role)) {
            stats.put("Mes biens actifs", lister(Statut.ACTIFS, PageRequest.of(0, 1)).getTotalElements());
            stats.put("Mes biens archivés", lister(Statut.ARCHIVES, PageRequest.of(0, 1)).getTotalElements());
        }
        return stats;
    }
}
