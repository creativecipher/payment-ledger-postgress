import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  effect,
  inject,
  input,
  viewChild,
} from '@angular/core';
import {
  BarController,
  BarElement,
  CategoryScale,
  Chart,
  Legend,
  LinearScale,
  Tooltip,
} from 'chart.js';

Chart.register(BarController, BarElement, CategoryScale, LinearScale, Legend, Tooltip);

export interface BarSeries {
  label: string;
  values: number[];
  /** One color for the series, or one for each bar when the bars mean different states. */
  color: string | string[];
}

/** A bar chart with a table of the same numbers for screen readers. */
@Component({
  selector: 'app-bar-chart',
  template: `
    <div class="plot" [style.height.px]="height()">
      <canvas #canvas aria-hidden="true"></canvas>
    </div>
    <div class="visually-hidden">
      <table>
        <caption>
          {{
            caption()
          }}
        </caption>
        <thead>
          <tr>
            <td></td>
            @for (item of series(); track item.label) {
              <th scope="col">{{ item.label }}</th>
            }
          </tr>
        </thead>
        <tbody>
          @for (label of labels(); track label; let index = $index) {
            <tr>
              <th scope="row">{{ label }}</th>
              @for (item of series(); track item.label) {
                <td>{{ item.values[index] }}</td>
              }
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
  styles: `
    :host {
      display: block;
      position: relative;
    }
    .plot {
      position: relative;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BarChart {
  readonly caption = input.required<string>();
  readonly labels = input.required<string[]>();
  readonly series = input.required<BarSeries[]>();
  readonly horizontal = input(false);
  readonly height = input(240);

  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  private chart?: Chart;

  constructor() {
    effect(() => this.draw());
    inject(DestroyRef).onDestroy(() => this.chart?.destroy());
  }

  private draw(): void {
    const horizontal = this.horizontal();
    const data = {
      labels: this.labels(),
      datasets: this.series().map(({ label, values, color }) => ({
        label,
        data: values,
        backgroundColor: color,
        maxBarThickness: 24,
        borderRadius: 4,
      })),
    };
    if (this.chart) {
      this.chart.data = data;
      this.chart.update();
      return;
    }

    const text = { color: '#666666', font: { family: "'IBM Plex Sans', sans-serif", size: 13 } };
    const names = { grid: { display: false }, border: { color: '#c2c2c2' }, ticks: text };
    const values = {
      beginAtZero: true,
      grid: { color: '#e7e7e7' },
      border: { display: false },
      ticks: { ...text, precision: 0, maxTicksLimit: 6 },
    };
    this.chart = new Chart(this.canvas().nativeElement, {
      type: 'bar',
      data,
      options: {
        indexAxis: horizontal ? 'y' : 'x',
        maintainAspectRatio: false,
        animation: false,
        interaction: { mode: 'index', axis: horizontal ? 'y' : 'x', intersect: false },
        scales: horizontal ? { x: values, y: names } : { x: names, y: values },
        plugins: {
          legend: {
            display: data.datasets.length > 1,
            align: 'start',
            labels: { ...text, boxWidth: 12, boxHeight: 12 },
          },
        },
      },
    });
  }
}
