package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

//JpaRepository<Role, Long> : entite Role, type Long
public interface RoleRepository
        extends JpaRepository<Role, Long> {

    Optional<Role> findByNom(String nom);
}
