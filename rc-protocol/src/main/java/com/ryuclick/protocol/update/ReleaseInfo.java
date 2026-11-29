package com.ryuclick.protocol.update;

/**
 * Release publicada en GitHub.
 *
 * @param version versión de la etiqueta (vX.Y.Z)
 * @param title   título de la release (o la etiqueta si no tiene)
 * @param pageUrl página de la release, siempre dentro del repositorio oficial
 */
public record ReleaseInfo(AppVersion version, String title, String pageUrl) {
}
