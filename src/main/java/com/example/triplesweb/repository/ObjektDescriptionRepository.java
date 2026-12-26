package com.example.triplesweb.repository;

import com.example.triplesweb.entity.ObjektDescription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ObjektDescriptionRepository extends JpaRepository<ObjektDescription, Long> {
    Optional<ObjektDescription> findByObjektKey(String objektKey);

    List<ObjektDescription> findByObjektKeyIn(Collection<String> objektKeys);

    interface KeyAndText {
        String getObjektKey();
        String getDescription();
    }

    @Query("select d.objektKey as objektKey, d.description as description from ObjektDescription d where d.description is not null")
    List<KeyAndText> findDescriptionTexts();
}
