/**
 * Update check and install. The only network code of the application: one request to the GitHub Releases API and the
 * download of one release asset plus {@code SHA256SUMS.txt}. Everything here except {@code UpdateFlow} and
 * {@code UpdateMenu} is free of JavaFX; the network sits behind {@link app.electrical.app.update.Transport}, so the logic
 * runs without it.
 */
package app.electrical.app.update;
