
package com.api.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.api.entity.Application;
import com.api.entity.EnvVariable;

@Repository
public interface EnvVariableRepository extends JpaRepository<EnvVariable, Long> {

    List<EnvVariable> findByApplication(Application application);

    List<EnvVariable> findByApplicationId(Long applicationId);

    void deleteByApplicationId(Long applicationId);

    Optional<EnvVariable> findByApplicationAndVarKey(
        Application application,
        String varKey
    );

    boolean existsByApplicationAndVarKey(
        Application application,
        String varKey
    );
}
