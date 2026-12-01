package com.fahad.mahisab

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.TextView

class EntryAdapter(
    context: Context,
    private val items: List<Entry>,
    private val onDelete: (Entry) -> Unit
) : BaseAdapter() {

    private val inflater = LayoutInflater.from(context)

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: inflater.inflate(R.layout.item_entry, parent, false)
        val entry = items[position]

        view.findViewById<TextView>(R.id.name).text = entry.name
        view.findViewById<TextView>(R.id.date).text = entry.date
        view.findViewById<TextView>(R.id.amount).text = entry.displayAmount()
        view.findViewById<Button>(R.id.delete).setOnClickListener { onDelete(entry) }

        return view
    }
}
