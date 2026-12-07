package cc.social.core;

/** The few scheduler operations CCSocial needs, so the logic can be tested without a running server. All callbacks run on the main thread. */
public interface Sched {
    interface Task {
        void cancel();
    }

    /** Runs soon on the main thread (immediately when already allowed to). */
    void main(Runnable r);

    Task repeat(Runnable r, long periodTicks);

    Task later(Runnable r, long delayTicks);

    /** Runs inline; repeating tasks never fire on their own (tests call the tick methods). */
    Sched DIRECT = new Sched() {
        @Override
        public void main(Runnable r) {
            r.run();
        }

        @Override
        public Task repeat(Runnable r, long periodTicks) {
            return () -> { };
        }

        @Override
        public Task later(Runnable r, long delayTicks) {
            return () -> { };
        }
    };
}
