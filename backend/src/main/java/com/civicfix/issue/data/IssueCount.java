package com.civicfix.issue.data;

import com.civicfix.issue.domain.CivicIssue;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.hibernate.query.criteria.JpaCriteriaQuery;
import org.hibernate.query.criteria.JpaRoot;
import org.hibernate.query.criteria.JpaSubQuery;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** Counts issues, but stops at a limit: nobody needs to know whether there are 740,112 or 740,113. */
@Repository
public class IssueCount {

    private final EntityManager entities;

    IssueCount(EntityManager entities) {
        this.entities = entities;
    }

    /** {@code select count(*) from (select id from civic_issue where … limit :limit)} */
    public long upTo(int limit, Specification<CivicIssue> wanted) {
        HibernateCriteriaBuilder cb = (HibernateCriteriaBuilder) entities.getCriteriaBuilder();
        JpaCriteriaQuery<Long> count = cb.createQuery(Long.class);
        JpaSubQuery<Tuple> some = count.subquery(Tuple.class);
        JpaRoot<CivicIssue> issue = some.from(CivicIssue.class);
        some.multiselect(issue.get("id").alias("id")).where(wanted.toPredicate(issue, count, cb)).fetch(limit);
        count.from(some);
        return entities.createQuery(count.select(cb.count())).getSingleResult();
    }
}
