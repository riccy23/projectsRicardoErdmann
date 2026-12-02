#include "vmm.h"
#include "output_utility.h"

#include <stdio.h>
#include <string.h>

#define MAX_PT_ENT 256 //Maximum of page entries
#define PAGE_SZ 256 //Page size
#define MAX_TLB_ENT 16 //Maximum of TLB entries
#define FRAME_SZ 256 //Frame size
#define MAX_FRAMES 64 //Maximum number of frames
//#define MAX_FRAMES_INITIAL 256 //TODO: This is only for use until FIFO is implemented
#define SZ_PHY_MEM (MAX_FRAMES * FRAME_SZ) //size of physical memory

#define GET_PAGE_NUM(x) ((x >> 8) & 0xFF)
#define GET_OFFSET(x) (x & 0xFF)

typedef struct{
    int page;
    int frame;
    bool valid;
}TLB;


/*FIFO STUFF*/
int queue[MAX_FRAMES]; //FIFO Queue for replacing pages
int queue_front = 0; //indicates to the front of the queue, so to the next Frame that is going to be replaced
int queue_end = 0; //indicates to the rear of the queuem so to the Frame that entered last

/**
 * Initialized a statistics object to zero.
 * @param stats A pointer to an uninitialized statistics object.
 */
static void statistics_initialize(Statistics *stats) {
    stats->tlb_hits = 0;
    stats->pagetable_hits = 0;
    stats->total_memory_accesses = 0;
}

Statistics simulate_virtual_memory_accesses(FILE *fd_addresses, FILE *fd_backing) {
    // Initialize statistics
    Statistics stats;
    statistics_initialize(&stats);

    // TODO: Implement your solution

    //Splitting up and reading the given addresses
    int virt_add;
    int page_table[MAX_PT_ENT];
    unsigned char physical_memory[MAX_FRAMES][FRAME_SZ];
    int next_free_frame = 0; //variable that holds the current position of the next free frame in the physical memory
    bool page_table_hit = false;
    int frame = -1;

    TLB tlb[MAX_TLB_ENT];
    int tlb_index_fifo = 0;
    bool tlb_hit = false;

    for(int i = 0; i<MAX_TLB_ENT;i++){ //initialize every tlb slot as invalid in the beginnig, because to this point there are no entries yet
        tlb[i].valid = false;
    }
    
    for(int i = 0;i<MAX_PT_ENT;i++){ //initializing every page table entry as non-valid
        page_table[i] = -1;
    }

    while(fscanf(fd_addresses, "%d",&virt_add) == 1){ //reading from the addresses-file until EOF got reached (!= 1)

        //splitting up the virtual address into page number and offset
        int page_num = GET_PAGE_NUM(virt_add);
        int offset = GET_OFFSET(virt_add);

        stats.total_memory_accesses++; //count up the number of simulated addresses
        
        tlb_hit = false;
        page_table_hit = true;

        //searching for the index where the current page number lies
        for(int i = 0; i<MAX_TLB_ENT;i++){
            if(tlb[i].valid == true && tlb[i].page == page_num){ //TLB HIT !!
                tlb_hit = true;
                frame = tlb[i].frame;
                stats.tlb_hits++;
                break;
            }
        }

        //from THIS point here we know if there was a TLB HIT or not

        // Asking the TLB first
        if (!tlb_hit) { // case when the current page is not found in the TLB (TLB MISS!)

            // PAGE FAULT
            if (page_table[page_num] == -1) { // checking if the current page is present in the page table or not
                page_table_hit = false;

                // Checking if the physical memory is full yet
                if (next_free_frame < MAX_FRAMES) {

                    fseek(fd_backing, page_num * PAGE_SZ, SEEK_SET); // jumping to the correct positon within the backing store
                    fread(physical_memory[next_free_frame], 1, PAGE_SZ, fd_backing); // reading the respective page into the physical memory

                    page_table[page_num] = next_free_frame; // remembers to what frame the current page points to

                    queue[queue_end] = page_num;              // inserting the current page into the fifo queue at the end, so currently this is the page which will get replaced last
                    queue_end = (queue_end + 1) % MAX_FRAMES; // puts the end reference one slot farther, basicially points to the empty slot (end)

                    frame = next_free_frame; //remebering the next frame which is free to use
                    next_free_frame++; // points to the next frame that is not occupied

                } else { // Physical memory ist full, all 64 frames are occupied, replacement needed

                    int victim_page = queue[queue_front];       // getting the page which is in the front of the queue, so the one which will get replaced next
                    int victim_frame = page_table[victim_page]; // get the frame where the page lies that will get sacrafieced

                    //search throug the TLB and invalidate the page/frame slot because the given page is no longer in the physical memory
                    for (int i = 0; i < MAX_TLB_ENT; i++) {
                        if (tlb[i].valid && tlb[i].page == victim_page) {
                        tlb[i].valid = false;
                        break;
                        }
                    }

                    page_table[victim_page] = -1; // make this page invalid because it no longer residies in the physical memory, it got sacraficed
                    page_table[page_num] = victim_frame; // the new page now resides inside the frame where a sacrafice just occured

                    // loading the needed frame into the physical memory
                    fseek(fd_backing, page_num * PAGE_SZ, SEEK_SET);
                    fread(physical_memory[victim_frame], 1, PAGE_SZ, fd_backing);

                    queue[queue_front] = page_num;
                    queue_front = (queue_front + 1) % MAX_FRAMES;

                    frame = victim_frame;

                }

                //refresh the TLB no matter if the physical memory was full or not
                tlb[tlb_index_fifo].page = page_num;
                tlb[tlb_index_fifo].frame = frame;
                tlb[tlb_index_fifo].valid = true;

                tlb_index_fifo = (tlb_index_fifo + 1) % MAX_TLB_ENT; //going to the next tlb slot

            } else { //PT HIT !!
                page_table_hit = true;

                frame = page_table[page_num];

                //if it was a PT HIT, we know that it was a TLB MISS, in that case the TLB has to be refreshed
                if (!tlb_hit) {
                    tlb[tlb_index_fifo].page = page_num;
                    tlb[tlb_index_fifo].frame = frame;
                    tlb[tlb_index_fifo].valid = true;
                    tlb_index_fifo = (tlb_index_fifo + 1) % MAX_TLB_ENT;
                }
                
            }
        }

        int physical_address = (frame * FRAME_SZ) + offset;
        unsigned char value = physical_memory[frame][offset];


        if(page_table_hit == true){ //only count the statistics up if there was a page table hit
            stats.pagetable_hits++;
        }
        

        print_access_results(virt_add, physical_address, value,tlb_hit,page_table_hit);
        

    }


    


    return stats;
}
