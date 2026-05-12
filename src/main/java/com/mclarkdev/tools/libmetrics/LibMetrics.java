package com.mclarkdev.tools.libmetrics;

import java.lang.Thread.State;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.HashMap;
import java.util.Set;

import org.json.JSONObject;;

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
	 * Increment the value of a single counter by one.
	 * 
	 * @param name
	 */
	public void hitCounter(String... name) {
		hitCounter(1, name);
	}

	/**
	 * Increment the value of a single counter by the specified value.
	 * 
	 * @param name
	 */
	public void hitCounter(double count, String... name) {
		if (name == null) {
			throw new IllegalArgumentException("name cannot be null");
		}

		synchronized (counterCache) {

			JSONObject outer = counterCache;
			for (int x = 0; x < name.length - 1; x++) {

				JSONObject inner = outer.optJSONObject(name[x]);
				if (inner == null) {

					inner = new JSONObject();
					outer.put(name[x], inner);
				}
				outer = inner;
			}

			String key = name[name.length - 1];
			double current = outer.optDouble(key, 0);
			outer.put(key, current + count);
		}
	}

	/**
	 * Get a single counter by name.
	 * 
	 * @param name
	 * @return
	 */
	public double getCounter(String... name) {
		if (name == null) {
			throw new IllegalArgumentException("name cannot be null");
		}

		JSONObject outer = counterCache;
		for (String key : name) {

			JSONObject inner = outer.optJSONObject(key);
			if (inner == null) {

				inner = new JSONObject();
				outer.put(key, inner);
			}
			outer = inner;
		}

		return outer.getDouble("value");
	}

	/**
	 * Set the value for a counter.
	 * 
	 * @param name
	 * @param value
	 */
	public void setValue(Object value, String... name) {
		if (name == null) {
			throw new IllegalArgumentException("name cannot be null");
		}

		synchronized (counterCache) {

			JSONObject outer = counterCache;
			for (int x = 0; x < name.length - 1; x++) {

				JSONObject inner = outer.optJSONObject(name[x]);
				if (inner == null) {

					inner = new JSONObject();
					outer.put(name[x], inner);
				}
				outer = inner;
			}

			String key = name[name.length - 1];
			outer.put(key, value);
		}
	}

	/**
	 * Delete a whole node from the metrics tree.
	 * 
	 * @param node
	 * @return
	 */
	public boolean deleteNode(String... node) {
		if (node == null) {
			throw new IllegalArgumentException("node cannot be null");
		}

		synchronized (counterCache) {

			JSONObject outer = counterCache;
			for (int x = 0; x < node.length - 1; x++) {

				JSONObject inner = outer.optJSONObject(node[x]);
				if (inner == null) {

					inner = new JSONObject();
					outer.put(node[x], inner);
				}
				outer = inner;
			}

			// Remove and return success
			String rem = node[node.length - 1];
			Object o = outer.remove(rem);
			return (o != null);
		}
	}

	/**
	 * Get the details of the counter cache.
	 * 
	 * @return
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
	 * Get a reference to the default metrics collector.
	 * 
	 * @return
	 */
	public static LibMetrics instance() {
		return instance(null);
	}

	/**
	 * Get a reference to a named metrics collector.
	 * 
	 * @return
	 */
	public static synchronized LibMetrics instance(String cache) {
		cache = (cache != null) ? cache : "default";

		if (!caches.containsKey(cache)) {
			caches.put(cache, new LibMetrics());
		}
		return caches.get(cache);
	}
}
