package com.linkedin.metadata.entity.storage;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;

import io.datahubproject.metadata.context.OperationContext;
import io.datahubproject.metadata.context.PrimaryStorageContext;
import io.datahubproject.metadata.context.ReadPreference;
import io.datahubproject.metadata.context.StorageTarget;
import io.datahubproject.test.metadata.context.TestOperationContexts;
import io.ebean.Database;
import org.mockito.Mockito;
import org.testng.annotations.Test;

public class PrimaryStorageResolverTest {

  @Test
  public void resolveTarget_readPreferenceWithoutReadPool_fallsBackToPrimary() {
    PrimaryStorageRegistry registry = new PrimaryStorageRegistry(false);
    registry.register(StorageTarget.PRIMARY, Mockito.mock(Database.class));
    PrimaryStorageResolver resolver = new PrimaryStorageResolver(registry, ReadPreference.PRIMARY);

    OperationContext opContext =
        TestOperationContexts.systemContextNoValidate().withReadPreference(ReadPreference.READ);

    assertEquals(resolver.resolveTarget(opContext, false), StorageTarget.PRIMARY);
  }

  @Test
  public void resolveTarget_readPoolRegistered_usesReadForReads() {
    Database primary = Mockito.mock(Database.class);
    Database read = Mockito.mock(Database.class);
    PrimaryStorageRegistry registry = new PrimaryStorageRegistry(true);
    registry.register(StorageTarget.PRIMARY, primary);
    registry.register(StorageTarget.READ, read);
    PrimaryStorageResolver resolver = new PrimaryStorageResolver(registry, ReadPreference.READ);

    OperationContext opContext =
        TestOperationContexts.systemContextNoValidate().withReadPreference(ReadPreference.READ);

    assertEquals(resolver.resolveTarget(opContext, false), StorageTarget.READ);
    assertEquals(resolver.resolveEbean(opContext, false), read);
    assertEquals(resolver.resolveEbeanPrimary(), primary);
  }

  @Test
  public void resolveTarget_forUpdate_alwaysPrimary() {
    Database primary = Mockito.mock(Database.class);
    Database read = Mockito.mock(Database.class);
    PrimaryStorageRegistry registry = new PrimaryStorageRegistry(true);
    registry.register(StorageTarget.PRIMARY, primary);
    registry.register(StorageTarget.READ, read);
    PrimaryStorageResolver resolver = new PrimaryStorageResolver(registry, ReadPreference.READ);

    OperationContext opContext =
        TestOperationContexts.systemContextNoValidate().withReadPreference(ReadPreference.READ);

    assertEquals(resolver.resolveTarget(opContext, true), StorageTarget.PRIMARY);
    assertEquals(resolver.resolveEbean(opContext, true), primary);
  }

  @Test
  public void buildDefaultPrimaryStorageContext_distinctReplica_includesPreferenceInCacheKey() {
    PrimaryStorageRegistry registry = new PrimaryStorageRegistry(true);
    registry.register(StorageTarget.PRIMARY, Mockito.mock(Database.class));
    registry.register(StorageTarget.READ, Mockito.mock(Database.class));

    PrimaryStorageContext context =
        PrimaryStorageResolver.buildDefaultPrimaryStorageContext(registry);

    assertEquals(context.getReadPreference(), ReadPreference.READ);
    assertFalse(context.getCacheKeyComponent().isEmpty());
  }

  @Test
  public void buildDefaultPrimaryStorageContext_splitPool_omitsPreferenceFromCacheKey() {
    PrimaryStorageRegistry registry = new PrimaryStorageRegistry(false);
    registry.register(StorageTarget.PRIMARY, Mockito.mock(Database.class));
    registry.register(StorageTarget.READ, Mockito.mock(Database.class));

    PrimaryStorageContext context =
        PrimaryStorageResolver.buildDefaultPrimaryStorageContext(registry);

    assertEquals(context.getReadPreference(), ReadPreference.READ);
    assertFalse(context.isIncludeReadPreferenceInEntityCacheKey());
  }
}
