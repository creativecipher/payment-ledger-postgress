import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/** Code points from the bootstrap-icons font. Only the ones in use, to keep the CSS small. */
const ICONS = {
  dashboard: 'f3f4',
  pay: 'f6c0',
  history: 'f292',
  ledger: 'f444',
  profile: 'f4d7',
  logout: 'f1c3',
  bell: 'f18a',
  menu: 'f479',
  close: 'f659',
  success: 'f26b',
  failed: 'f623',
  waiting: 'f293',
  started: 'f28a',
  info: 'f431',
  warning: 'f33b',
  link: 'f470',
  search: 'f52a',
  back: 'f12f',
  refresh: 'f116',
  empty: 'f42d',
} as const;

export type IconName = keyof typeof ICONS;

@Component({
  selector: 'app-icon',
  template: '{{ glyph() }}',
  host: { 'aria-hidden': 'true' },
  styles: `
    :host {
      font-family: 'bootstrap-icons';
      font-weight: 400;
      line-height: 1;
      flex: none;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Icon {
  readonly name = input.required<IconName>();
  protected readonly glyph = computed(() => String.fromCharCode(parseInt(ICONS[this.name()], 16)));
}
