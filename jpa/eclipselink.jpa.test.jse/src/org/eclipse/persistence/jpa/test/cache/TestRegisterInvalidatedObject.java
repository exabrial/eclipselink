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
//       - 2475: Registering an invalidated object puts two clones in UnitOfWorkImpl.cloneMapping
package org.eclipse.persistence.jpa.test.cache;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;

import javax.persistence.EntityManager;
import javax.persistence.EntityManagerFactory;

import org.eclipse.persistence.config.ReferenceMode;
import org.eclipse.persistence.descriptors.ClassDescriptor;
import org.eclipse.persistence.internal.identitymaps.CacheKey;
import org.eclipse.persistence.internal.sessions.AbstractSession;
import org.eclipse.persistence.internal.sessions.UnitOfWorkImpl;
import org.eclipse.persistence.jpa.JpaHelper;
import org.eclipse.persistence.jpa.test.framework.DDLGen;
import org.eclipse.persistence.jpa.test.framework.Emf;
import org.eclipse.persistence.jpa.test.framework.EmfRunner;
import org.eclipse.persistence.sessions.server.Server;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * UnitOfWorkImpl.cloneAndRegisterObject refreshes an invalidated original by running a query in
 * the unit of work itself. That query clones and registers the object, then cloneAndRegisterObject
 * registers its own clone too, so cloneMapping holds two clones of the same row.
 */
@RunWith(EmfRunner.class)
public class TestRegisterInvalidatedObject {
    private static final int PARENT_ID = 1;
    private static final int CHILD_ID = 2;

    @Emf(name = "register-invalidated-object", createTables = DDLGen.DROP_CREATE,
            classes = {InvalidatedParent.class, InvalidatedChild.class})
    private EntityManagerFactory emf;

    @Before
    public void before() {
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
        em = emf.createEntityManager();
        try {
            assertNotNull(em.find(InvalidatedParent.class, PARENT_ID).getChild().label);
        } finally {
            em.close();
        }
    }

    /**
     * The issue's steps: read into the shared cache, invalidate, register in a unit of work.
     */
    @Test
    public void testRegisterInvalidatedObjectClonesOnce() {
        Server session = JpaHelper.getServerSession(emf);
        Object original = session.getIdentityMapAccessor().getFromIdentityMap(CHILD_ID, InvalidatedChild.class);
        assertNotNull(original);
        session.getIdentityMapAccessor().invalidateObject(CHILD_ID, InvalidatedChild.class);

        EntityManager em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            UnitOfWorkImpl uow = (UnitOfWorkImpl) JpaHelper.getEntityManager(em).getUnitOfWork();
            uow.registerExistingObject(original);
            assertEquals(1, countClones(uow, InvalidatedChild.class));
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
    }

    @Test
    public void testInvalidationDuringRegistrationClonesOnce() {
        AbstractSession session = (AbstractSession) JpaHelper.getServerSession(emf);
        Object original = session.getIdentityMapAccessor().getFromIdentityMap(CHILD_ID, InvalidatedChild.class);
        assertNotNull(original);
        UnitOfWorkImpl uow = new UnitOfWorkImpl(session, ReferenceMode.HARD) {
            boolean invalidated;

            @Override
            public void checkAndRefreshInvalidObject(Object object, CacheKey key, ClassDescriptor descriptor) {
                // Simulate invalidation after registration starts, just before the refresh check.
                if (object == original && !invalidated) {
                    invalidated = true;
                    session.getIdentityMapAccessor().invalidateObject(CHILD_ID, InvalidatedChild.class);
                }
                super.checkAndRefreshInvalidObject(object, key, descriptor);
            }
        };
        try {
            Object clone = uow.registerExistingObject(original);
            assertSame(clone, uow.registerExistingObject(original));
            assertEquals(1, countClones(uow, InvalidatedChild.class));
        } finally {
            uow.release();
        }
    }

    /**
     * The issue's indirect relation symptom: a lazy reference from a valid parent to an
     * invalidated child registers the shared child the same way.
     */
    @Test
    public void testLazyReferenceToInvalidatedObjectClonesOnce() {
        JpaHelper.getServerSession(emf).getIdentityMapAccessor().invalidateObject(CHILD_ID, InvalidatedChild.class);

        EntityManager em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            assertNotNull(em.find(InvalidatedParent.class, PARENT_ID).getChild().label);
            UnitOfWorkImpl uow = (UnitOfWorkImpl) JpaHelper.getEntityManager(em).getUnitOfWork();
            assertEquals(1, countClones(uow, InvalidatedChild.class));
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
    }

    /**
     * The registered clone must still carry the refreshed data, and it must be the clone the
     * unit of work returns for that id.
     */
    @Test
    public void testRegisterInvalidatedObjectIsRefreshed() {
        Server session = JpaHelper.getServerSession(emf);
        Object original = session.getIdentityMapAccessor().getFromIdentityMap(CHILD_ID, InvalidatedChild.class);
        assertNotNull(original);

        EntityManager em = emf.createEntityManager();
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
        session.getIdentityMapAccessor().invalidateObject(CHILD_ID, InvalidatedChild.class);

        em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            UnitOfWorkImpl uow = (UnitOfWorkImpl) JpaHelper.getEntityManager(em).getUnitOfWork();
            InvalidatedChild clone = (InvalidatedChild) uow.registerExistingObject(original);
            assertEquals("updated", clone.label);
            assertSame(clone, em.find(InvalidatedChild.class, CHILD_ID));
            assertEquals(1, countClones(uow, InvalidatedChild.class));
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
    }

    /**
     * After an early transaction the refresh builds the clone from the row and leaves the shared
     * original invalid. That clone must be the only one.
     */
    @Test
    public void testRegisterInvalidatedObjectInEarlyTransactionClonesOnce() {
        Server session = JpaHelper.getServerSession(emf);
        Object original = session.getIdentityMapAccessor().getFromIdentityMap(CHILD_ID, InvalidatedChild.class);
        assertNotNull(original);
        session.getIdentityMapAccessor().invalidateObject(CHILD_ID, InvalidatedChild.class);

        EntityManager em = emf.createEntityManager();
        try {
            em.getTransaction().begin();
            UnitOfWorkImpl uow = (UnitOfWorkImpl) JpaHelper.getEntityManager(em).getUnitOfWork();
            uow.beginEarlyTransaction();
            Object clone = uow.registerExistingObject(original);
            assertSame(clone, em.find(InvalidatedChild.class, CHILD_ID));
            assertEquals(1, countClones(uow, InvalidatedChild.class));
        } finally {
            if (em.getTransaction().isActive()) {
                em.getTransaction().rollback();
            }
            em.close();
        }
    }

    private static int countClones(UnitOfWorkImpl uow, Class<?> type) {
        int count = 0;
        for (Object clone : uow.getCloneMapping().keySet()) {
            if (type.isInstance(clone)) {
                count++;
            }
        }
        return count;
    }
}
