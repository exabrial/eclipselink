/*
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v. 2.0 which is available at
 * http://www.eclipse.org/legal/epl-2.0,
 * or the Eclipse Distribution License v. 1.0 which is available at
 * http://www.eclipse.org/org/documents/edl-v10.php.
 *
 * SPDX-License-Identifier: EPL-2.0 OR BSD-3-Clause
 */

// Contributors:
//     03/04/2025 - mb-dbc-dk
//       - 2378: Original reproducer, https://github.com/eclipse-ee4j/eclipselink/issues/2378
//     12/02/2026 - Jonathan S. Fisher
//       - 2378: A converted primary key gives a different cache key on find() than on a query
package org.eclipse.persistence.jpa.converter;

import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;

import org.eclipse.persistence.jpa.converter.converters.PkTypeToObjectConverter;
import org.eclipse.persistence.jpa.converter.model.pk.ConvertEntityObjectPk;
import org.eclipse.persistence.jpa.converter.model.pk.PkType;
import org.eclipse.persistence.jpa.test.framework.DDLGen;
import org.eclipse.persistence.jpa.test.framework.Emf;
import org.eclipse.persistence.jpa.test.framework.EmfRunner;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * The converter writes a Long, but the driver reads back an Integer. The field classification
 * is Object, so neither value is normalized. find() keys the cache with the written value and
 * a query keys it with the read value, so one row has two identities.
 */
@RunWith(EmfRunner.class)
public class TestConvertedPrimaryKeyIdentity {
    private static final String SELECT_ALL = "SELECT e FROM ConvertEntityObjectPk e";

    @Emf(name = "converted-pk-identity", createTables = DDLGen.DROP_CREATE,
         classes = { ConvertEntityObjectPk.class, PkTypeToObjectConverter.class })
    private EntityManagerFactory emf;

    @Before
    public void before() {
        EntityManager em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            em.createQuery("DELETE FROM ConvertEntityObjectPk e").executeUpdate();
            em.persist(new ConvertEntityObjectPk(PkType.ALPHA, "alpha"));
            em.getTransaction().commit();
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
    }

    /**
     * Issue reproducer: persist() caches the entity under the written key, find() hits that
     * entry, and the query builds a second instance under the read key.
     */
    @Test
    public void testFindAndQueryReturnSameInstance() {
        EntityManager em = emf.createEntityManager();
        try {
            ConvertEntityObjectPk byFind = em.find(ConvertEntityObjectPk.class, PkType.ALPHA);
            ConvertEntityObjectPk byQuery = em.createQuery(SELECT_ALL, ConvertEntityObjectPk.class).getSingleResult();
            Assert.assertNotNull(byFind);
            Assert.assertSame(byFind, byQuery);
        } finally {
            em.close();
        }
    }

    /**
     * Issue symptom: removing the query instance does not remove the find() cache entry.
     */
    @Test
    public void testRemovedEntityIsNotFound() {
        EntityManager em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            Assert.assertNotNull(em.find(ConvertEntityObjectPk.class, PkType.ALPHA));
            em.remove(em.createQuery(SELECT_ALL, ConvertEntityObjectPk.class).getSingleResult());
            em.getTransaction().commit();
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }

        em = emf.createEntityManager();
        try {
            Assert.assertNull(em.find(ConvertEntityObjectPk.class, PkType.ALPHA));
        } finally {
            em.close();
        }
    }

    /**
     * Root cause: the id key from CMP3Policy.createPrimaryKeyFromId does not match the key
     * from ObjectBuilder.extractPrimaryKeyFromRow.
     */
    @Test
    public void testQueryLoadedEntityIsCachedUnderIdKey() {
        emf.getCache().evictAll();
        EntityManager em = emf.createEntityManager();
        try {
            em.createQuery(SELECT_ALL, ConvertEntityObjectPk.class).getSingleResult();
        } finally {
            em.close();
        }
        Assert.assertTrue(emf.getCache().contains(ConvertEntityObjectPk.class, PkType.ALPHA));
    }
}
