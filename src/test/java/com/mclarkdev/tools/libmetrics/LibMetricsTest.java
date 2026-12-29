package com.mclarkdev.tools.libmetrics;

import static org.junit.Assert.*;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.Test;

public class LibMetricsTest {

	@Test
	public void readsLeavesAndNeverCreatesMissingPaths() {
		LibMetrics metrics = LibMetrics.instance("read");
		metrics.hitCounter(2.5, "api", "calls");
		metrics.hitCounter("api", "calls");
		metrics.setValue(5, "total");
		String before = metrics.getDetails().toString();
		assertEquals(3.5, metrics.getCounter("api", "calls"), 0);
		assertEquals(5, metrics.getCounter("total"), 0);
		assertEquals(0, metrics.getCounter("missing", "child"), 0);
		assertEquals(0, metrics.getCounter("total", "child"), 0);
		assertEquals(0, metrics.getCounter("api"), 0);
		assertFalse(metrics.deleteNode("total", "child"));
		assertFalse(metrics.deleteNode("missing", "child"));
		assertEquals(before, metrics.getDetails().toString());
		assertTrue(metrics.deleteNode("api", "calls"));
		assertTrue(metrics.deleteNode("api"));
		assertEquals(5, metrics.getCounter("total"), 0);
	}

	@Test
	public void readsDuringUpdatesPreserveAllWrites() throws Exception {
		LibMetrics metrics = LibMetrics.instance("concurrent");
		FutureTask<Void> writer = new FutureTask<>(() -> {
			for (int i = 0; i < 1000; i++) {
				metrics.hitCounter("api", "calls");
			}
		}, null);
		new Thread(writer).start();
		for (int i = 0; i < 1000; i++) {
			metrics.getCounter("api", "calls");
			assertFalse(metrics.deleteNode("api", "calls", "missing"));
		}
		writer.get(5, TimeUnit.SECONDS);
		assertEquals(1000, metrics.getCounter("api", "calls"), 0);
	}

	@Test
	public void requiresAPath() {
		LibMetrics metrics = LibMetrics.instance("empty");
		assertThrows(IllegalArgumentException.class, () -> metrics.getCounter());
		assertThrows(IllegalArgumentException.class, () -> metrics.deleteNode((String[]) null));
	}
}
