# Operating System Scheduling

## 1. Why CPU Scheduling Matters

CPU scheduling decides which process in the ready queue runs next on the processor. Because many processes compete for a small number of CPU cores, a good scheduler must balance fairness, throughput and response time. 进程调度（CPU scheduling）决定就绪队列中的哪个进程获得处理器；当多个进程争用少量 CPU 核心时，调度器需要在公平性、吞吐量和响应时间之间取得平衡。

## 2. Scheduling Criteria

Common criteria for comparing scheduling algorithms are CPU utilization, system throughput, turnaround time, waiting time and response time. Turnaround time is the total time from submission to completion; waiting time is the time spent waiting in the ready queue; response time is the time until the first response is produced. 常见的调度评价指标包括 CPU 利用率、吞吐量、周转时间、等待时间和响应时间。

## 3. First-Come First-Served (FCFS)

First-Come First-Served is the simplest CPU scheduling algorithm: the process that requests the CPU first is allocated the CPU first. It is non-preemptive and is implemented with a FIFO queue. FCFS is simple and fair in arrival order, but it suffers from the convoy effect: one long CPU-bound process can make many short processes wait a long time. 先来先服务（FCFS）调度按到达顺序分配 CPU，实现简单，但可能出现护航效应，使短进程等待很久。

## 4. Shortest Job First (SJF)

Shortest Job First selects the process with the smallest next CPU burst. SJF gives the minimum average waiting time among all non-preemptive algorithms, but it requires knowing the next burst length in advance. In practice the next burst is estimated with an exponential average of the previous bursts. 最短作业优先（SJF）选择下一次 CPU 执行时间最短的作业，平均等待时间最小，但需要提前知道执行时间，通常用指数平滑来预测。

## 5. Round Robin (RR)

Round robin assigns each process a fixed time quantum and switches when the quantum expires. A time quantum of 4 milliseconds is typical. The scheduler takes the first process from the ready queue, lets it run for one quantum, and then moves it to the tail of the queue if it is still ready. Round robin is preemptive and favours response time; however, if the quantum is too small, context-switch overhead grows, and if it is too large, round robin degenerates into FCFS. 轮转调度（round robin）为每个进程分配固定的时间片，时间片用完就切换到就绪队列的下一个进程。时间片过小会增大上下文切换开销，过大则退化为先来先服务。

Consider three processes with burst times 24, 3 and 3 milliseconds. With a quantum of 4 ms, round robin produces many context switches but short processes finish quickly, giving a much better average response time than FCFS.

## 6. Priority Scheduling and Aging

Priority scheduling gives the CPU to the ready process with the highest priority. Priority can be defined internally (time limits, memory requirements) or externally (importance of the user). A major problem is starvation: a low-priority process may wait forever. Aging solves this by gradually increasing the priority of processes that wait for a long time. 优先级调度可能造成低优先级进程饥饿（starvation），老化（aging）通过逐步提高等待进程的优先级来解决。

## 7. Multilevel Feedback Queue (MLFQ)

A multilevel feedback queue uses several ready queues with different priorities. A new process enters the highest-priority queue and gets a small quantum; if it uses the whole quantum, it is demoted to a lower-priority queue. This lets short interactive jobs finish quickly while long CPU-bound jobs migrate downward, approximating SJF without knowing burst lengths in advance. 多级反馈队列（MLFQ）设置多个不同优先级的就绪队列，进程用完时间片后降级，从而让交互式短作业优先完成。

## 8. 进程与线程

进程（process）是操作系统进行资源分配的基本单位，拥有独立的地址空间、打开的文件和进程控制块。线程（thread）是 CPU 调度的基本单位，同一进程内的多个线程共享地址空间，但各自拥有独立的程序计数器、栈和寄存器。因此线程切换比进程切换更轻量，进程之间则天然相互隔离。内核级线程由操作系统调度，用户级线程由线程库调度。
