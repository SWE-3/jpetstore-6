/*
 * 파일 개요: 양육 계획 체크리스트의 진행 표시.
 * 묶음별 "완료 수/전체" 갱신과 전체 진행 막대 갱신. 체크 상태는 저장하지 않음.
 */
document.querySelectorAll('[data-checklist]').forEach(function (list) {
  var boxes = list.querySelectorAll('input[type="checkbox"]');
  var bar = document.createElement('progress');
  var text = document.createElement('span');
  var head = document.createElement('p');
  head.className = 'check-progress';
  head.setAttribute('aria-live', 'polite');
  bar.max = boxes.length;
  bar.setAttribute('aria-label', '체크 진행');
  head.append(bar, text);
  list.before(head);

  function update() {
    var done = list.querySelectorAll('input:checked').length;
    bar.value = done;
    text.textContent = done + ' / ' + boxes.length + ' 완료';
    list.querySelectorAll('.care-plan-day').forEach(function (card) {
      card.classList.toggle('is-done', !card.querySelector('input:not(:checked)'));
    });
  }
  list.addEventListener('change', update);
  update();
});
