package io.github.samzhu.topplecat.gradle;

import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;

/** Optional inputs for an explicit schema refresh. */
public abstract class ToppleCatSchemaExtension {
  /** Namespaces to include. Empty discovers application namespaces after migrations. */
  public abstract ListProperty<String> getNamespaces();

  /** Qualified table names to generate. Empty generates every returned table. */
  public abstract ListProperty<String> getShareableTables();

  /** Optional Java package for generated table sources. */
  public abstract Property<String> getPackageName();

  /** Optional offline Liquibase snapshot. */
  public abstract RegularFileProperty getSnapshotFile();

  /** Optional static Liquibase entry point and pinned runtime overrides. */
  public abstract MapProperty<String, String> getRebuildSettings();
}
