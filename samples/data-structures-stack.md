# Data Structures: Stacks and Queues

Stacks and queues are two fundamental linear data structures. Both store elements in a sequence, but they differ in the order in which elements are removed. 栈和队列是两种最基本的线性数据结构，它们的区别在于元素的取出顺序。

## 1. The Stack ADT

A **stack** is a linear data structure that follows the **Last-In-First-Out (LIFO)** principle: the most recently pushed element is the first one to be popped. 栈遵循后进先出（LIFO）原则：最后入栈的元素最先出栈。

### 1.1 Core operations

- `push(x)` adds an element x to the top of the stack.
- `pop()` removes and returns the top element; it is an error to pop an empty stack.
- `peek()` (or `top()`) returns the top element without removing it.
- `isEmpty()` returns true when the stack contains no elements.

All four operations take O(1) time when the stack is implemented with a dynamic array or a singly linked list. 使用动态数组或单链表实现栈时，push、pop、peek 和 isEmpty 的时间复杂度均为 O(1)。

### 1.2 Applications of stacks

Stacks appear wherever the most recent item must be handled first. The **call stack** of a computer stores return addresses, local variables and saved registers for active function calls; when a function returns, its frame is popped from the stack. Stacks are also used to evaluate postfix expressions, to check whether parentheses are balanced, and to implement undo in editors. 栈还用于表达式求值、括号匹配和编辑器的撤销功能。

A classic problem is to decide whether a string of brackets such as `([]{})` is balanced. The algorithm pushes every opening bracket and pops when a matching closing bracket appears; if the stack is empty at the end, the brackets are balanced.

## 2. The Queue ADT

A **queue** is a linear data structure that follows the **First-In-First-Out (FIFO)** principle: the element that has been waiting the longest is removed first. 队列遵循先进先出（FIFO）原则：最早入队的元素最先出队。

### 2.1 Core operations

- `enqueue(x)` adds x at the rear of the queue.
- `dequeue()` removes and returns the element at the front.
- `front()` returns the front element without removing it.
- `isEmpty()` returns true when the queue is empty.

### 2.2 Applications of queues

Queues model waiting lines, printer jobs, message buffers and breadth-first search (BFS). In an operating system the ready queue holds processes that are waiting for the CPU; round robin scheduling and first-come first-served scheduling both rely on a queue. 在操作系统中，就绪队列保存等待 CPU 的进程，轮转调度和先来先服务调度都依赖队列。

## 3. Circular Queue and Deque

A simple array-based queue wastes space after elements are dequeued, because the front index keeps moving forward. A **circular queue** wraps the rear index back to the beginning using modulo arithmetic, so the array is reused efficiently. 循环队列通过取模运算复用数组空间，避免假溢出。

A **deque** (double-ended queue) allows insertion and removal at both ends. A deque can be used as a stack or as a queue, and it is the data structure behind sliding-window algorithms.

## 4. Stack and Queue Comparison

| Structure | Order | Insert | Remove | Typical use |
| --- | --- | --- | --- | --- |
| Stack | LIFO | push at top | pop from top | call stack, undo, bracket matching |
| Queue | FIFO | enqueue at rear | dequeue at front | scheduling, BFS, buffers |

| 数据结构 | 顺序 | 插入位置 | 删除位置 | 典型应用 |
| --- | --- | --- | --- | --- |
| 栈 | 后进先出 | 栈顶 | 栈顶 | 函数调用、括号匹配 |
| 队列 | 先进先出 | 队尾 | 队头 | 进程调度、广度优先搜索 |

## 5. Summary

Stacks and queues are both simple, yet they are the building blocks of schedulers, parsers and graph algorithms. If you remember one difference, remember the order: a stack removes the newest element (LIFO) while a queue removes the oldest element (FIFO). 栈取出最新元素，队列取出最早元素。
