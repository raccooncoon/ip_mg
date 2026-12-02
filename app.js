'use strict';

const STORAGE_KEY = 'todos.v1';

// ---------- 저장소 ----------
const load = () => {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY)) ?? [];
  } catch {
    return [];
  }
};

const save = (todos) => {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(todos));
  } catch {
    /* 사생활 보호 모드 등에서는 저장 생략 */
  }
};

// ---------- 순수 상태 변환 ----------
const newId = () => crypto.randomUUID?.() ?? String(Date.now() + Math.random());

const addTodo = (todos, text) => [...todos, { id: newId(), text, done: false }];
const toggleTodo = (todos, id) => todos.map((t) => (t.id === id ? { ...t, done: !t.done } : t));
const editTodo = (todos, id, text) => todos.map((t) => (t.id === id ? { ...t, text } : t));
const removeTodo = (todos, id) => todos.filter((t) => t.id !== id);
const clearDone = (todos) => todos.filter((t) => !t.done);

const FILTERS = {
  all: () => true,
  active: (t) => !t.done,
  done: (t) => t.done,
};

// ---------- 상태 ----------
let state = { todos: load(), filter: 'all' };

const setState = (patch) => {
  state = { ...state, ...patch };
  save(state.todos);
  render();
};

const updateTodos = (fn) => setState({ todos: fn(state.todos) });

// ---------- DOM ----------
const $ = (sel) => document.querySelector(sel);
const listEl = $('#todo-list');
const countEl = $('#todo-count');

const renderItem = (todo) => {
  const li = document.createElement('li');
  li.className = `todo-item${todo.done ? ' done' : ''}`;
  li.dataset.id = todo.id;

  const checkbox = document.createElement('input');
  checkbox.type = 'checkbox';
  checkbox.checked = todo.done;
  checkbox.setAttribute('aria-label', '완료 표시');

  const text = document.createElement('span');
  text.className = 'text';
  text.textContent = todo.text;
  text.title = '더블클릭하여 수정';

  const del = document.createElement('button');
  del.type = 'button';
  del.className = 'delete';
  del.textContent = '✕';
  del.setAttribute('aria-label', '삭제');

  li.append(checkbox, text, del);
  return li;
};

const render = () => {
  const visible = state.todos.filter(FILTERS[state.filter]);
  const activeCount = state.todos.filter(FILTERS.active).length;

  listEl.replaceChildren(
    ...(visible.length
      ? visible.map(renderItem)
      : [Object.assign(document.createElement('li'), { className: 'empty', textContent: '항목이 없습니다' })])
  );

  countEl.textContent = `남은 할 일 ${activeCount}개`;

  document.querySelectorAll('.filters button').forEach((btn) =>
    btn.classList.toggle('active', btn.dataset.filter === state.filter)
  );
};

const startEdit = (li) => {
  const id = li.dataset.id;
  const textEl = li.querySelector('.text');
  const input = Object.assign(document.createElement('input'), {
    className: 'edit',
    value: textEl.textContent,
    maxLength: 200,
  });

  let finished = false;
  const finish = (commit) => {
    if (finished) return;
    finished = true;
    const value = input.value.trim();
    if (!commit) return render();
    updateTodos((todos) => (value ? editTodo(todos, id, value) : removeTodo(todos, id)));
  };

  input.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') finish(true);
    if (e.key === 'Escape') finish(false);
  });
  input.addEventListener('blur', () => finish(true));

  textEl.replaceWith(input);
  input.focus();
  input.select();
};

// ---------- 이벤트 ----------
$('#todo-form').addEventListener('submit', (e) => {
  e.preventDefault();
  const input = $('#todo-input');
  const text = input.value.trim();
  if (!text) return;
  updateTodos((todos) => addTodo(todos, text));
  input.value = '';
});

listEl.addEventListener('change', (e) => {
  const li = e.target.closest('.todo-item');
  if (li && e.target.type === 'checkbox') updateTodos((todos) => toggleTodo(todos, li.dataset.id));
});

listEl.addEventListener('click', (e) => {
  const li = e.target.closest('.todo-item');
  if (li && e.target.classList.contains('delete')) updateTodos((todos) => removeTodo(todos, li.dataset.id));
});

listEl.addEventListener('dblclick', (e) => {
  const li = e.target.closest('.todo-item');
  if (li && e.target.classList.contains('text')) startEdit(li);
});

$('.filters').addEventListener('click', (e) => {
  const filter = e.target.dataset?.filter;
  if (filter) setState({ filter });
});

$('#clear-done').addEventListener('click', () => updateTodos(clearDone));

render();
