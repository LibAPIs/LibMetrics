package com.mclarkdev.tools.libmetrics;

import java.lang.Thread.State;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.HashMap;
import java.util.Set;

import org.json.JSONObject;

/**
 * LibMetrics // LibMetrics
 *
 * A simple java helper library for collecting application runtime metrics.
 * 
 * @author Matthew R. Clark (MClarkDev.com, 2021-2026)
 */
public class LibMetrics {

	private static final HashMap<String, LibMetrics> caches = new HashMap<>();

	private final JSONObject counterCache;

	private LibMetrics() {
		counterCache = new JSONObject();
	}

	/**
	 * Increments a counter by one. Missing or nonnumeric values start at zero.
	 * Each path component is a separate key. For example, {@code "http", "hits"}
	 * selects {@code hits} inside {@code http}. Writes replace non-object parents
	 * with objects.
	 *
	 * @param name one or more keys from the root to the counter
	 * @throws IllegalArgumentException if the path is null or empty
	 */
	public void hitCounter(String... name) {
		hitCounter(1, name);
	}

	/**
	 * Increments a counter by the supplied amount. Missing or nonnumeric values start at zero.
	 * Each path component is a separate key. For example, {@code "http", "hits"}
	 * selects {@code hits} inside {@code http}. Writes replace non-object parents
	 * with objects.
	 *
	 * @param count amount to add, which may be negative
	 * @param name one or more keys from the root to the counter
	 * @throws IllegalArgumentException if the path is null or empty
	 */
	public void hitCounter(double count, String... name) {
		synchronized (counterCache) {
			JSONObject parent = parentOf(name, true);
			String key = name[name.length - 1];
			parent.put(key, parent.optDouble(key, 0) + count);
		}
	}

	/**
	 * Read a counter without creating or replacing nodes.
	 *
	 * @param name path to the counter
	 * @return the numeric value, or zero for a missing or non-numeric counter
	 */
	public double getCounter(String... name) {
		synchronized (counterCache) {
			JSONObject parent = parentOf(name, false);
			return parent == null ? 0 : parent.optDouble(name[name.length - 1], 0);
		}
	}

	/**
	 * Set the value for a counter.
	 *
	 * @param value new value
	 * @param name path to the counter
	 */
	public void setValue(Object value, String... name) {
		synchronized (counterCache) {
			JSONObject parent = parentOf(name, true);
			parent.put(name[name.length - 1], value);
		}
	}

	/**
	 * Delete a whole node from the metrics tree.
	 *
	 * @param node path to the node
	 * @return true if the node was removed
	 */
	public boolean deleteNode(String... node) {
		synchronized (counterCache) {
			JSONObject parent = parentOf(node, false);
			return parent != null && parent.remove(node[node.length - 1]) != null;
		}
	}

	// Called with counterCache locked. Only writes may create intermediate nodes.
	private JSONObject parentOf(String[] path, boolean create) {
		if (path == null || path.length == 0) {
			throw new IllegalArgumentException("counter path cannot be null or empty");
		}
		JSONObject parent = counterCache;
		for (int i = 0; i < path.length - 1; i++) {
			JSONObject child = parent.optJSONObject(path[i]);
			if (child == null) {
				if (!create) {
					return null;
				}
				child = new JSONObject();
				parent.put(path[i], child);
			}
			parent = child;
		}
		return parent;
	}

	/**
	 * Exposes this collector's current metrics tree. Changes to the returned object
	 * affect subsequent reads.
	 *
	 * @return the live JSON object backing this collector
	 */
	public JSONObject getDetails() {

		return counterCache;
	}

	/**
	 * Hit a run counter for the method currently being executed.
	 */
	public static void hitMethodRunCounter() {
		StackTraceElement e = new Throwable().getStackTrace()[1];
		String[] classes = (e.getClassName() + "." + e.getMethodName()).split("\\.");
		instance("methods").hitCounter(classes);
	}

	/**
	 * Update system metrics.
	 */
	public static void updateSystemMetrics() {

		// Update system runtime statistics
		Runtime runtime = Runtime.getRuntime();
		long uptime = ManagementFactory.getRuntimeMXBean().getUptime();

		// Current time
		instance("jvm").setValue(System.currentTimeMillis(), "system", "time", "now");
		instance("jvm").setValue(uptime, "system", "time", "running");

		// Get and update JVM memory used
		double memUsed = (double) (runtime.totalMemory() - runtime.freeMemory());
		instance("jvm").setValue(memUsed, "system", "jvm", "memory", "used");

		// Get and update JVM memory free
		double memFree = (double) (runtime.freeMemory());
		instance("jvm").setValue(memFree, "system", "jvm", "memory", "free");

		// Get and update JVM memory total
		double memTotal = (double) (runtime.totalMemory());
		instance("jvm").setValue(memTotal, "system", "jvm", "memory", "total");

		// Get and update JVM memory max
		double memMax = (double) (runtime.maxMemory());
		instance("jvm").setValue(memMax, "system", "jvm", "memory", "max");

		// Update JVM garbage collection statistics
		for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {

			String name = gc.getName().replace(" ", "_");
			instance("jvm").setValue(gc.getCollectionCount(), "system", "jvm", "gc", name, "count");
			instance("jvm").setValue(gc.getCollectionTime(), "system", "jvm", "gc", name, "time");
		}

		// Update JVM thread statistics
		Set<Thread> threadSet = Thread.getAllStackTraces().keySet();
		Thread[] threads = threadSet.toArray(new Thread[threadSet.size()]);
		instance("jvm").setValue(threads.length, "system", "jvm", "threads", "count");

		// Get the state of each thread
		HashMap<State, Integer> threadStates = new HashMap<>();
		for (Thread thread : threads) {
			int current = threadStates.getOrDefault(thread.getState(), 0);
			threadStates.put(thread.getState(), current + 1);
		}

		// Update thread state counters
		for (State state : threadStates.keySet()) {
			instance("jvm").setValue(threadStates.get(state), "system", "jvm", "threads", "state", state.toString());
		}
	}

	/**
	 * Selects the same cache as {@code instance("default")}.
	 *
	 * @return the shared default collector
	 */
	public static LibMetrics instance() {
		return instance(null);
	}

	/**
	 * Looks up a collector by name, creating it on first use. Distinct names
	 * have independent counter trees.
	 *
	 * @param cache cache name, or {@code null} to select {@code "default"}
	 * @return the shared collector for that name
	 */
	public static synchronized LibMetrics instance(String cache) {
		cache = (cache != null) ? cache : "default";

		if (!caches.containsKey(cache)) {
			caches.put(cache, new LibMetrics());
		}
		return caches.get(cache);
	}
}
