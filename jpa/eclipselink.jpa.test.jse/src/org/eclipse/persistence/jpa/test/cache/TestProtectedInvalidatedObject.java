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
//     07/25/2025 - vladziv
//       - 2475: Original report, https://github.com/eclipse-ee4j/eclipselink/issues/2475
//     12/02/2026 - Jonathan S. Fisher
//       - 2475: An isolated client session replaces the refreshed protected instance with a stale one
package org.eclipse.persistence.jpa.test.cache;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;

import org.eclipse.persistence.config.CacheIsolationType;
import org.eclipse.persistence.config.DescriptorCustomizer;
import org.eclipse.persistence.config.HintValues;
import org.eclipse.persistence.config.QueryHints;
import org.eclipse.persistence.descriptors.ClassDescriptor;
import org.eclipse.persistence.internal.jpa.EntityManagerImpl;
import org.eclipse.persistence.internal.sessions.AbstractSession;
import org.eclipse.persistence.jpa.JpaHelper;
import org.eclipse.persistence.jpa.test.framework.DDLGen;
import org.eclipse.persistence.jpa.test.framework.Emf;
import org.eclipse.persistence.jpa.test.framework.EmfRunner;
import org.eclipse.persistence.jpa.test.framework.Property;
import org.eclipse.persistence.sessions.server.Server;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * An isolated client session refreshes an invalidated shared object by running a query on itself.
 * That query registers a fresh protected instance. The session then clones the shared object,
 * which the query did not refresh, and that stale clone replaces the fresh instance.
 */
@RunWith(EmfRunner.class)
public class TestProtectedInvalidatedObject {
    private static final int PARENT_ID = 1;
    private static final int CHILD_ID = 2;

    public static class ProtectedIsolation implements DescriptorCustomizer {
        @Override
        public void customize(ClassDescriptor descriptor) {
            descriptor.setCacheIsolation(CacheIsolationType.PROTECTED);
        }
    }

    @Emf(name = "protected-invalidated-object", createTables = DDLGen.DROP_CREATE,
            classes = {InvalidatedParent.class, InvalidatedChild.class},
            properties = {
                @Property(name = "eclipselink.descriptor.customizer.InvalidatedParent",
                        value = "org.eclipse.persistence.jpa.test.cache.TestProtectedInvalidatedObject$ProtectedIsolation"),
                @Property(name = "eclipselink.descriptor.customizer.InvalidatedChild",
                        value = "org.eclipse.persistence.jpa.test.cache.TestProtectedInvalidatedObject$ProtectedIsolation")})
    private EntityManagerFactory emf;

    @Before
    public void before() {
        Server session = JpaHelper.getServerSession(emf);
        assertTrue(session.getDescriptor(InvalidatedChild.class).getCachePolicy().isProtectedIsolation());

        EntityManager em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            em.createQuery("DELETE FROM InvalidatedParent p").executeUpdate();
            em.createQuery("DELETE FROM InvalidatedChild c").executeUpdate();
            InvalidatedChild child = new InvalidatedChild();
            child.id = CHILD_ID;
            child.label = "child";
            InvalidatedParent parent = new InvalidatedParent();
            parent.id = PARENT_ID;
            parent.child = child;
            em.persist(child);
            em.persist(parent);
            em.getTransaction().commit();
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
        emf.getCache().evictAll();

        // Load both into the shared cache, with the shared parent's lazy reference instantiated.
        assertEquals("child", readChildLabelThroughParent());

        em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            assertEquals(1, em.createNativeQuery(
                    "UPDATE INVALIDATEDCHILD SET LABEL = 'updated' WHERE ID = " + CHILD_ID).executeUpdate());
            em.getTransaction().commit();
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
        assertNotNull(session.getIdentityMapAccessor().getFromIdentityMap(CHILD_ID, InvalidatedChild.class));
        session.getIdentityMapAccessor().invalidateObject(CHILD_ID, InvalidatedChild.class);
    }

    /**
     * AbstractSession.createProtectedInstanceFromCachedData: a read-only query builds the
     * protected parent, and its lazy reference clones the invalidated shared child.
     */
    @Test
    public void testLazyReferenceToInvalidatedProtectedObjectIsRefreshed() {
        assertEquals("updated", readChildLabelThroughParent());
    }

    /**
     * IsolatedClientSessionIdentityMapAccessor.getAndCloneCacheKeyFromParent: a cache lookup
     * that accepts invalidated objects clones the invalidated shared child.
     */
    @Test
    public void testCacheLookupOfInvalidatedProtectedObjectIsRefreshed() {
        assertEquals("updated", readChildFromProtectedCache().label);
    }

    @Test
    public void testCacheLookupOfInvalidatedProtectedObjectWithCascadedLocks() {
        ClassDescriptor descriptor = JpaHelper.getServerSession(emf).getDescriptor(InvalidatedChild.class);
        boolean previous = descriptor.shouldAcquireCascadedLocks();
        descriptor.setShouldAcquireCascadedLocks(true);
        try {
            assertEquals("updated", readChildFromProtectedCache().label);
        } finally {
            descriptor.setShouldAcquireCascadedLocks(previous);
        }
    }

    private InvalidatedChild readChildFromProtectedCache() {
        EntityManager em = emf.createEntityManager();
        try {
            AbstractSession readOnlySession = (AbstractSession) em.unwrap(EntityManagerImpl.class).getReadOnlySession();
            assertTrue(readOnlySession.isIsolatedClientSession());
            return (InvalidatedChild) readOnlySession.getIdentityMapAccessor().getFromIdentityMap(CHILD_ID, InvalidatedChild.class, true);
        } finally {
            em.close();
        }
    }

    /**
     * A read-only query executes on the isolated client session, not in a unit of work.
     */
    private String readChildLabelThroughParent() {
        EntityManager em = emf.createEntityManager();
        try {
            InvalidatedParent parent = em.createQuery("SELECT p FROM InvalidatedParent p WHERE p.id = :id", InvalidatedParent.class)
                    .setParameter("id", PARENT_ID)
                    .setHint(QueryHints.READ_ONLY, HintValues.TRUE)
                    .getSingleResult();
            return parent.getChild().label;
        } finally {
            em.close();
        }
    }
}
